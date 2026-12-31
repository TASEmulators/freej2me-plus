/*
	This file is part of FreeJ2ME.

	FreeJ2ME is free software: you can redistribute it and/or modify
	it under the terms of the GNU General Public License as published by
	the Free Software Foundation, either version 3 of the License, or
	(at your option) any later version.

	FreeJ2ME is distributed in the hope that it will be useful,
	but WITHOUT ANY WARRANTY; without even the implied warranty of
	MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
	GNU General Public License for more details.

	You should have received a copy of the GNU General Public License
	along with FreeJ2ME.  If not, see http://www.gnu.org/licenses/
*/
package javax.bluetooth.impls;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;

import netplay.wan.DeviceIdentity;
import netplay.wan.WanClient;

import org.recompile.mobile.Mobile;

// Transport for JSR-82 over TCP/IP
public class NetworkTransport
{
	private static final String MULTICAST_GROUP = "239.47.250.1";
	private static final int MULTICAST_PORT = 47251;

	// Interval at which this instance announces itself on the network. If this
	// instance wasn't acknowledged by any peer yet, it broadcasts faster so
	// that initial discovery can happen sooner (useful for hosts that are just
	// opening for connection).
	private static final int BROADCAST_INTERVAL_MS = 3000;

	// How long a peer can remain unresponsive before being removed from the
	// peer list.
	private static final int PEER_TIMEOUT_MS = 10000;

	// How long service searches / connection attempts wait for a peer's
	// services to show up in its announcements before giving up.
	static final int SERVICE_WAIT_MS = 4000;
	private static final int SERVICE_POLL_MS = 200;

	// How long an inquiry waits for at least one peer announcement before
	// completing. This is done to prevent cases where a client would end up
	// running an inquiry before a host's first announcement and would thus
	// creat an empty device list, not finding a target to connect.
	private static final int PEER_WAIT_MS = 3500;

	// Minimum gap between direct replies to the same peer. Must be a large
	// value otherwise we risk instances replying to each other indefinitely.
	private static final long ECHO_MIN_INTERVAL_MS = 7000;

	// Device Class reported for Netplay peers (major 0x200, minor 0x04).
	private static final int PEER_CLASS = 0x200 | 0x04;

	private static volatile NetworkTransport instance;

	// This instance's identity
	private final String localBtAddr;
	private final String localFriendlyName;
	private final String localIp;
	private static volatile String localJarFilename = ""; // Currently loaded JAR filename (for netplay discovery)
	private static volatile String localJarMD5 = ""; // Currently loaded JAR MD5 (for netplay discovery)

	// Discovered peers, retrieved from UDP announcements
	private final ConcurrentHashMap<String, PeerAnnouncement> discoveredPeers = new ConcurrentHashMap<String, PeerAnnouncement>();

	// Services that this instance offers
	private final ConcurrentHashMap<String, ServiceInfo> localServices = new ConcurrentHashMap<String, ServiceInfo>();

	// Direct peer (from mobile.bt.peer=<ip[:port]>), in order to allow connections
	// to specific peers in a network.
	private final String directPeerIp;
	private final int directPeerPort; // 0 when the peer didn't specify a port

	private volatile boolean running = true;
	private volatile boolean announceRequested = false;
	private Thread broadcastThread;
	private Thread unicastListenerThread;
	private Thread rendezvousListenerThread;

	// Port peers unicast announcements to. This port is EXCLUSIVE
	// to this process, so delivery never depends on who bound the shared
	// rendezvous port first. (On Windows, unicast/broadcast sent to a port
	// shared via SO_REUSEADDR reaches only the most recently bound socket,
	// which causes an issue where the client that started first never hears
	// anything from other instances)
	private volatile int listenPort = MULTICAST_PORT;
	private volatile DatagramSocket unicastSock;
	private volatile DatagramSocket rendezvousSock;

	// Rate limiter for the direct reply we send when a peer is first heard.
	private final ConcurrentHashMap<String, Long> lastEchoMs = new ConcurrentHashMap<String, Long>();

	// Rate limiter for probe answers, keyed by port.
	private final ConcurrentHashMap<String, Long> lastProbeReplyMs = new ConcurrentHashMap<String, Long>();

	// Signalled whenever the peer map or a peer's services change, so that
	// inquiries and service searches complete as soon as the answer arrives
	// instead of polling for it, which can take a while.
	private final Object peerLock = new Object();
	private final long startedAtMs = System.currentTimeMillis();

	// Multicast can be blocked by access points or filtered by host
	// firewalls, this flag allows falling back to broadcast, localhost
	// and unicast. Since this is LAN-only for now, it doesn't have much use.
	private final boolean multicastEnabled =
		!"false".equalsIgnoreCase(System.getProperty("mobile.bt.multicast", "true"));

	private NetworkTransport(String localBtAddr, String friendlyName, String directPeerIp, int directPeerPort) throws IOException
	{
		this.localBtAddr = localBtAddr;
		this.localFriendlyName = friendlyName;
		this.directPeerIp = directPeerIp;
		this.directPeerPort = directPeerPort;
		this.localIp = getNonLoopbackIP();

		Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "LAN transport up (IP: " + localIp + ")");
		Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Local BT address: " + localBtAddr + " (" + friendlyName + ")");
		if (directPeerIp != null) { Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Direct peer: " + directPeerIp); }
	}

	public static synchronized NetworkTransport init(String localBtAddr, String friendlyName)
	{
		if (instance != null) { return instance; }

		String directPeer = System.getProperty("mobile.bt.peer", null);
		int directPeerPort = 0;

		// If directPeer contains a port <ip:port>, split it off since
		// we push announcements to the Netplay's UDP port.
		if (directPeer != null && directPeer.indexOf(':') >= 0)
		{
			String[] parts = directPeer.split(":", 2);
			directPeer = parts[0];
			try { directPeerPort = Integer.parseInt(parts[1]); }
			catch (NumberFormatException e) { } // Fallback to shared announce port
		}

		String name = friendlyName;
		String configName = System.getProperty("mobile.bt.name", null);
		if (configName != null && configName.length() > 0) { name = configName; }

		try
		{
			NetworkTransport transport = new NetworkTransport(localBtAddr, name, directPeer, directPeerPort);
			transport.startDiscovery();
			instance = transport;
			startWanLink(name);
			return transport;
		}
		catch (IOException e)
		{
			Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Failed to start LAN transport: " + e.getMessage());
			return null;
		}
	}

	public static NetworkTransport getInstance() { return instance; }

	private static void startWanLink(String friendlyName)
	{
		// Gate WAN connectivity behind the networking flag. Returning here lets
		// LAN keep working as it did before, completely oblivious to this flag.
		if (!Mobile.enableNetworking)
		{
			Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Networking is disabled, working in LAN mode");
			return;
		}

		HashMap<String, String> settings = (Mobile.config == null) ? null : Mobile.config.sysSettings;
		String rendezvous = System.getProperty("mobile.bt.rendezvous", null);

		DeviceIdentity identity = null;
		if (settings != null)
		{
			if (rendezvous == null) { rendezvous = settings.get("netplayRendezvous"); }
			if (rendezvous != null && rendezvous.trim().length() > 0)
			{
				identity = DeviceIdentity.makeIdentity(settings,
					new Runnable() { public void run() { Mobile.config.saveSystemConfig(); } });
			}
		}

		// No rendezvous endpoint specified? We have nothing to connect to.
		if (rendezvous == null || rendezvous.trim().length() == 0) { return; }

		System.setProperty("mobile.bt.rendezvous", rendezvous.trim());
		System.setProperty("mobile.bt.name", friendlyName);
		System.setProperty("mobile.bt.wan", Mobile.enableNetworking ? "allow" : "deny");

		WanLink link = WanLink.init(identity);
		if (link != null) { link.setLocalJar(localJarFilename, localJarMD5); }
	}


	// Applies whatever relay address and networking flag the emulator config
	// holds right now.
	public static synchronized void restartWan()
	{
		NetworkTransport self = instance;
		String spec = Mobile.config.sysSettings.get("netplayRendezvous").trim();

		WanLink current = WanLink.getInstance();
		if (!Mobile.enableNetworking || spec.length() == 0)
		{
			if (current != null) { current.shutdown(); }
			System.clearProperty("mobile.bt.rendezvous");
			return;
		}

		System.setProperty("mobile.bt.rendezvous", spec);

		if (current != null) { current.retarget(spec); return; }
		if (self != null) { startWanLink(self.localFriendlyName); }
	}

	private void startDiscovery()
	{
		// Start UDP broadcast thread (announce ourselves, pretty much)
		broadcastThread = new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				DatagramSocket sock = null;
				try
				{
					// Create the socket announcements are SENT from.
					sock = new DatagramSocket();
					sock.setBroadcast(true);

					// Don't advertise a port we are not listening on yet. We
					// must wait for the unicast socket to be bound first
					// otherwise the announcement would carry a shared port and
					// if this is running on a system where only one instance can 
					// hold said port, nobody hears from nobody.
					long bindDeadline = System.currentTimeMillis() + 2000;
					while (running && unicastSock == null && System.currentTimeMillis() < bindDeadline)
					{
						try { Thread.sleep(20); }
						catch (InterruptedException e) { return; }
					}

					while (running)
					{
						// Clear the announce flag since we're preparing one.
						announceRequested = false;
						
						// setLoadedJar() and registerService() may run after
						// the broadcast thread started, and the loaded game
						// offered services can change, so send a freshly-built
						// announcement every time.
						byte[] announceMsg = buildAnnouncement().getBytes("UTF-8");

						try
						{
							// Send to multicast group
							if (multicastEnabled)
							{
								try
								{
									InetAddress group = InetAddress.getByName(MULTICAST_GROUP);
									DatagramPacket pkt = new DatagramPacket(announceMsg, announceMsg.length, group, MULTICAST_PORT);
									sock.send(pkt);
								}
								catch (Exception e) { } // Multicast not available
							}

							// Also send to broadcast address
							try
							{
								InetAddress broadcast = InetAddress.getByName("255.255.255.255");
								DatagramPacket pkt = new DatagramPacket(announceMsg, announceMsg.length, broadcast, MULTICAST_PORT);
								sock.send(pkt);
							}
							catch (Exception e) { } // Broadcast not available

							// Also send to localhost (LAN-play and the only thing i tested so far)
							try
							{
								InetAddress localhost = InetAddress.getByName("127.0.0.1");
								DatagramPacket pkt = new DatagramPacket(announceMsg, announceMsg.length, localhost, MULTICAST_PORT);
								sock.send(pkt);
							}
							catch (Exception e) { } // Nothing we can do if localhost fails

							// Push directly to the configured peer as well
							// (the --netplay=ip[:port] argument that FJ2ME+ can
							// launch with, or set by the netplay dialog).
							if (directPeerIp != null && directPeerIp.length() > 0)
							{
								try
								{
									InetAddress peer = InetAddress.getByName(directPeerIp);
									DatagramPacket pkt = new DatagramPacket(announceMsg, announceMsg.length, peer, (directPeerPort > 0) ? directPeerPort : MULTICAST_PORT);
									sock.send(pkt);
								}
								catch (Exception e) { }
							}


							// Push directly to every known peer's exclusive unicast
							// port so later instances binding the shared rendezvous
							// port cannot cut off existing peers, and service updates
							// also arrive immediately. Pretty much required for
							// more complex BT multiplayer setups involving RFCOMM
							// channels.
							for (PeerAnnouncement peer : discoveredPeers.values())
							{
								if (peer.port <= 0 || peer.ip == null || peer.ip.length() == 0) { continue; }
								try
								{
									InetAddress peerAddr = InetAddress.getByName(peer.ip);
									DatagramPacket pkt = new DatagramPacket(announceMsg, announceMsg.length, peerAddr, peer.port);
									sock.send(pkt);
								}
								catch (Exception e) { } // Peer may be gone; pruneThread cleans it up
							}
						}
						catch (Exception e) { }

						// Sleep so that registerService()/setLoadedJar() can
						// trigger an immediate announcement round instead of
						// waiting for the next periodic one. Makes discovery
						// a bit snappier.
						try
						{
							// Announce faster if no peers have found this yet. Makes detection way faster.
							long interval = discoveredPeers.isEmpty() ? BROADCAST_INTERVAL_MS >> 3 : BROADCAST_INTERVAL_MS;
							long deadline = System.currentTimeMillis() + interval;
							while (running && !announceRequested && System.currentTimeMillis() < deadline)
							{
								Thread.sleep(SERVICE_POLL_MS);
							}
						}
						catch (InterruptedException e) { break; }
					}
				}
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Broadcast thread error: " + e.getMessage());
				}
				finally
				{
					if (sock != null) { sock.close(); }
				}
			}
		}, "Netplay-Broadcast");
		broadcastThread.setDaemon(true);
		broadcastThread.start();

		// Start UDP unicast listener thread (discover other peers)
		unicastListenerThread = new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				// 8KB should be more than enough for peer data
				byte[] buf = new byte[8192];

				while (running)
				{
					if (unicastSock == null)
					{
						DatagramSocket us = null;
						try
						{
							us = new DatagramSocket(0);
							// probes are broadcast from the unicast socket
							us.setBroadcast(true);
							listenPort = us.getLocalPort();
						}
						catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Could not bind unicast announcement port: " + e.getMessage()); }
						
						if (us == null)
						{
							try { Thread.sleep(SERVICE_WAIT_MS); }
							catch (InterruptedException e) { break; }
							continue;
						}
						try { us.setSoTimeout(500); }
						catch (Exception e) { } // Ignore it
						unicastSock = us;
						Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Announcement listener on port: " + listenPort);
					}

					pollSocket(unicastSock, buf);
				}

				if (unicastSock != null) { unicastSock.close(); }
			}
		}, "Netplay-UnicastListener");
		unicastListenerThread.setDaemon(true);
		unicastListenerThread.start();

		// Shared rendezvous listener thread
		rendezvousListenerThread = new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				byte[] buf = new byte[8192];

				while (running)
				{
					if (rendezvousSock == null)
					{
						rendezvousSock = bindListenerSocket();
						if (rendezvousSock != null)
						{
							try { rendezvousSock.setSoTimeout(500); }
							catch (Exception e) { } // Ignore it
						}
						else
						{
							Mobile.log(Mobile.LOG_WARNING, NetworkTransport.class.getName() + ": " + "Rendezvous port " + MULTICAST_PORT + " unavailable; relying on the exclusive port only");
							try { Thread.sleep(SERVICE_WAIT_MS); }
							catch (InterruptedException e) { break; }
							continue;
						}
					}
		
					pollSocket(rendezvousSock, buf);
				}
	
				if (rendezvousSock != null) { rendezvousSock.close(); }
			}
		}, "Netplay-RendezvousListener");
		rendezvousListenerThread.setDaemon(true);
		rendezvousListenerThread.start();

		// Peers may go offline as often as others come online, we can't keep
		// an infinitely-growing list of these, so clean offline ones.
		Thread pruneThread = new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				while (running)
				{
					try { Thread.sleep(PEER_TIMEOUT_MS); }
					catch (InterruptedException e) { break; }
					long cutoff = System.currentTimeMillis() - PEER_TIMEOUT_MS;
					for (java.util.Iterator<java.util.Map.Entry<String, PeerAnnouncement>> it =
						 discoveredPeers.entrySet().iterator(); it.hasNext(); )
					{
						java.util.Map.Entry<String, PeerAnnouncement> entry = it.next();
						if (entry.getValue().lastSeen < cutoff)
						{
							Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": Pruned peer " + entry.getKey());
							it.remove();
							// Remove all echo entries for this peer
							String prefix = entry.getKey() + "@";
							for (java.util.Iterator<String> ent = lastEchoMs.keySet().iterator(); ent.hasNext(); )
							{
								if (ent.next().startsWith(prefix)) { ent.remove(); }
							}
						}
					}
				}
			}
		}, "Netplay-PeerCleaner");
		pruneThread.setDaemon(true);
		pruneThread.start();
	}

	private DatagramSocket bindListenerSocket()
	{
		// Try multicast with SO_REUSEADDR so multiple instances can listen
		try
		{
			MulticastSocket msock = new MulticastSocket(null);
			msock.setReuseAddress(true);
			msock.bind(new java.net.InetSocketAddress(MULTICAST_PORT));
			InetAddress group = InetAddress.getByName(MULTICAST_GROUP);

			// Try joining on the default interface
			try { msock.joinGroup(group); }
			catch (Exception e) { } // Per-interface joins might work, so try them below

			try
			{
				java.util.Enumeration<java.net.NetworkInterface> ifaces = java.net.NetworkInterface.getNetworkInterfaces();
				if (ifaces != null)
				{
					while (ifaces.hasMoreElements())
					{
						java.net.NetworkInterface iface = ifaces.nextElement();
						if (!iface.isUp()) { continue; }
						try { msock.joinGroup(new java.net.InetSocketAddress(group, MULTICAST_PORT), iface); }
						catch (Exception e) { } // Interface doesn't support multicast
					}
				}
			}
			catch (Exception e) { } // Keep default-interface join

			msock.setTimeToLive(1); // LAN-only
			Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Joined multicast group " + MULTICAST_GROUP + ":" + MULTICAST_PORT);
			return msock;
		}
		catch (Exception e)
		{
			// Fallback to a plain socket: broadcast + localhost only.
			try
			{
				DatagramSocket dsock = new DatagramSocket(null);
				dsock.setReuseAddress(true);
				dsock.bind(new java.net.InetSocketAddress(MULTICAST_PORT));
				Mobile.log(Mobile.LOG_WARNING, NetworkTransport.class.getName() + ": " + "Multicast not available, using broadcast + localhost only");
				return dsock;
			}
			catch (Exception e2)
			{
				Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Could not bind announcement port " + MULTICAST_PORT + ": " + e2.getMessage());
				return null;
			}
		}
	}

	private void pollSocket(DatagramSocket sock, byte[] buf)
	{
		if (sock == null) { return; }

		// Reads from the socket until it either blocks or dies and send data
		// to the peer map. A dead socket is nulled anyway, so it gets bound
		// again in the next loop.
		while (true)
		{
			try
			{
				DatagramPacket pkt = new DatagramPacket(buf, buf.length);
				sock.receive(pkt);

				String msg = new String(pkt.getData(), 0, pkt.getLength(), "UTF-8").trim();
				if (msg.startsWith("BT_ANNOUNCE ")) { handleAnnouncement(msg, pkt.getAddress(), false); }
				else if (msg.startsWith("BT_PROBE "))
				{
					// A probe is a special kind of announcement that demands
					// an answer (it's an instance checking the network to
					// see if anyone's there), so check who sent it and answer
					// right away.
					String body = msg.substring("BT_PROBE ".length());

					// Our own probe comes back through multicast and loopback.
					int sep = body.indexOf(' ');
					String prober = (sep < 0) ? body : body.substring(0, sep);
					if (!normalizeAddr(prober).equals(normalizeAddr(localBtAddr)))
					{
						handleAnnouncement("BT_ANNOUNCE " + body, pkt.getAddress(), true);
						answerProbe(pkt.getAddress(), pkt.getPort());
					}
				}
			}
			catch (SocketTimeoutException e) { return; } // nothing more waiting
			catch (Exception e)
			{
				try { sock.close(); }
				catch (Exception ex) { } // Ignore it
				if (sock == unicastSock) { unicastSock = null; }
				if (sock == rendezvousSock) { rendezvousSock = null; }
				return;
			}
		}
	}

	private void answerProbe(InetAddress senderAddr, int senderPort)
	{
		if (senderAddr == null || senderPort <= 0) { return; }

		String key = senderAddr.getHostAddress() + ":" + senderPort;
		long now = System.currentTimeMillis();
		Long last = lastProbeReplyMs.get(key);

		// Minimum gap between answers sent to the same prober, so that a
		// constant stream of answers can't happen and end up in a spinlock.
		if (last != null && now - last.longValue() < 200) { return; }
		lastProbeReplyMs.put(key, Long.valueOf(now));

		try
		{
			byte[] data = buildAnnouncement().getBytes("UTF-8");
			DatagramPacket pkt = new DatagramPacket(data, data.length, senderAddr, senderPort);
			DatagramSocket s = unicastSock;
			if (s != null) { s.send(pkt); }
			else
			{
				DatagramSocket tmp = new DatagramSocket();
				try { tmp.send(pkt); }
				finally { tmp.close(); }
			}
		}
		catch (Exception e) { } // Prober may be gone; it will probe again
	}

	// Ask every instance on the LAN to announce itself now, so we can properly
	// detect and connect to them.
	public void sendProbe()
	{
		DatagramSocket s = unicastSock;
		if (s == null) { return; } // Listener is not up yet

		try
		{
			byte[] probe = ("BT_PROBE " + buildAnnouncement().substring("BT_ANNOUNCE ".length())).getBytes("UTF-8");
			sendProbeRound(s, probe);
		}
		catch (Exception e) { }
	}

	private void sendProbeRound(DatagramSocket s, byte[] probe)
	{
		try
		{
			if (multicastEnabled)
			{
				try
				{
					InetAddress group = InetAddress.getByName(MULTICAST_GROUP);
					s.send(new DatagramPacket(probe, probe.length, group, MULTICAST_PORT));
				}
				catch (Exception e) { } // Multicast not available
			}

			try { s.send(new DatagramPacket(probe, probe.length, InetAddress.getByName("255.255.255.255"), MULTICAST_PORT)); }
			catch (Exception e) { } // Broadcast not available

			try { s.send(new DatagramPacket(probe, probe.length, InetAddress.getByName("127.0.0.1"), MULTICAST_PORT)); }
			catch (Exception e) { }

			if (directPeerIp != null && directPeerIp.length() > 0)
			{
				try
				{
					InetAddress peer = InetAddress.getByName(directPeerIp);
					s.send(new DatagramPacket(probe, probe.length, peer, (directPeerPort > 0) ? directPeerPort : MULTICAST_PORT));
				}
				catch (Exception e) { }
			}

			for (PeerAnnouncement peer : discoveredPeers.values())
			{
				if (peer.port <= 0 || peer.ip == null || peer.ip.length() == 0) { continue; }
				try { s.send(new DatagramPacket(probe, probe.length, InetAddress.getByName(peer.ip), peer.port)); }
				catch (Exception e) { }
			}
		}
		catch (Exception e) { }
	}

	// Ask the broadcast thread to send an announcement round right away
	// instead of waiting for the next periodic one. Called when something
	// peers care about changed (service registered, loaded JAR, etc).
	public void announceNow() { announceRequested = true; }

	// =====================================================================
	// Announcement format
	// =====================================================================

	private String buildAnnouncement()
	{
		String jarSlot = (localJarFilename != null && localJarFilename.length() > 0) ? encodeField(localJarFilename) : "-";
		String md5Slot = (localJarMD5 != null && localJarMD5.length() > 0) ? localJarMD5 : "-";

		// Build the services to be announced as well.
		StringBuilder sb = new StringBuilder();
		for (ServiceInfo svc : localServices.values())
		{
			if (sb.length() > 0) { sb.append('|'); }
			sb.append(svc.psm).append(';')
				.append(encodeField(svc.uuid)).append(';')
				.append(encodeField(svc.tcpHost)).append(';')
				.append(svc.tcpPort).append(';')
				.append(encodeField(svc.serviceName)).append(';')
				.append(svc.isL2cap ? "L2CAP" : "RFCOMM");
		}
		
		// The port slot advertises where THIS instance listens, so that
		// peers can reply there. Should facilitate proper Netplay later.
		return "BT_ANNOUNCE " + localBtAddr + " " + localIp + " " + listenPort + " "
			+ encodeField(localFriendlyName) + " " + jarSlot + " " + md5Slot + " " + (sb.length() > 0 ? sb.toString() : "-");
	}

	private static ServiceInfo[] parseServices(String field)
	{
		if (field == null || field.length() == 0 || field.equals("-")) { return new ServiceInfo[0]; }
		String[] records = field.split("\\|", -1);
		List<ServiceInfo> list = new ArrayList<ServiceInfo>();
		for (int i = 0; i < records.length; i++)
		{
			String[] f = records[i].split(";", -1);
			if (f.length < 6) { continue; }
			try
			{
				list.add(new ServiceInfo(
					Integer.parseInt(f[0]),
					decodeField(f[1]),
					decodeField(f[4]),
					decodeField(f[2]),
					Integer.parseInt(f[3]),
					!"RFCOMM".equalsIgnoreCase(decodeField(f[5]))
				));
			}
			catch (NumberFormatException e) { } // Ignore malformed record.
		}
		return list.toArray(new ServiceInfo[0]);
	}

	private void handleAnnouncement(String msg, InetAddress senderAddr, boolean suppressEcho)
	{
		// Format: BT_ANNOUNCE <btAddr> <ip> <port> <friendlyName> <jar> <md5> <services>
		String[] parts = msg.split(" ", 8);
		if (parts.length < 8) { return; }

		String btAddr = normalizeAddr(parts[1]);
		String ip = parts[2];
		
		int port;
		try { port = Integer.parseInt(parts[3]); }
		catch (NumberFormatException e) { return; }
		String name = decodeField(parts[4]);

		String jarFilename = decodeField(parts[5]);
		String jarMD5 = decodeField(parts[6]);
		ServiceInfo[] services = parseServices(parts[7]);

		if (btAddr.equals(normalizeAddr(localBtAddr))) { return; } // Ignore self

		// Answer directly on the port the peer advertised for itself. Done
		// here so it also covers announcements that only ever reached us
		// through the shared rendezvous port.
		if (!suppressEcho && senderAddr != null && port > 0)
		{
			String key = normalizeAddr(btAddr) + "@" + senderAddr.getHostAddress() + ":" + port;
			long now = System.currentTimeMillis();
			Long last = (Long) lastEchoMs.get(key);
			
			if (last == null || now - last.longValue() >= ECHO_MIN_INTERVAL_MS)
			{
				lastEchoMs.put(key, Long.valueOf(now));
		
				try
				{
					byte[] data = buildAnnouncement().getBytes("UTF-8");
					DatagramPacket pkt = new DatagramPacket(data, data.length, senderAddr, port);
					DatagramSocket s = unicastSock;
					if (s != null) { s.send(pkt); }
					else
					{
						DatagramSocket tmp = new DatagramSocket();
						try { tmp.send(pkt); } finally { tmp.close(); }
					}
				}
				catch (Exception e) { } // Peer may be gone, retry on next round
			}
		}

		String actualIp = senderAddr.getHostAddress();
		
		// A packet that arrived via our own loopback carries no useful source
		// address, prefer the IP the sender advertised for itself.
		if (senderAddr.isLoopbackAddress() && ip != null && ip.length() > 0 && !"localhost".equals(ip)) { actualIp = ip; }
		
		// Announcements arrive every few seconds and keep the entry's 'lastSeen'
		// field updated and the peer's state alive.
		btAddr = normalizeAddr(btAddr);
		PeerAnnouncement existing = (PeerAnnouncement) discoveredPeers.get(btAddr);
		if (existing != null && (jarFilename == null || jarFilename.length() == 0))
		{
			jarFilename = existing.jarFilename;
			jarMD5 = existing.jarMD5;
		}
		
		if (services == null && existing != null) { services = existing.services; }

		boolean isNew = discoveredPeers.put(btAddr, new PeerAnnouncement(
			btAddr, actualIp, port, name, jarFilename, jarMD5, services,
			System.currentTimeMillis())) == null;

		synchronized (peerLock) { peerLock.notifyAll(); }
		
		if (isNew) { Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Discovered peer: " + name + " (" + btAddr + ") at " + actualIp + ":" + port + (jarFilename.length() > 0 ? " — " + jarFilename : "")); }
	}

	// Escape a value for the BT_ANNOUNCE format. % becomes %25 first, then
	// 'space/;/|' becomes %20/%3B/%7C.
	private static String encodeField(String value)
	{
		if (value == null || value.length() == 0 || value.equals("-")) { return ""; }
		return value.replace("%", "%25").replace(" ", "%20").replace(";", "%3B").replace("|", "%7C");
	}

	// Reverse of encodeField().
	private static String decodeField(String value)
	{
		if (value == null) { return ""; }
		return value.replace("%20", " ").replace("%3B", ";").replace("%7C", "|").replace("%25", "%");
	}

	private static String normalizeAddr(String addr)
	{
		if (addr == null) { return null; }
		return addr.trim().toUpperCase(Locale.ENGLISH);
	}

	// Expand a UUID to its full 32-hex-digit uppercase form. Short UUIDs
	// (16/32-bit) are expanded through the Bluetooth base UUID
	// (0000xxxx-0000-1000-8000-00805F9B34FB).
	private static String normalizeUuid(String uuid)
	{
		if (uuid == null) { return ""; }
		String u = uuid.trim().toUpperCase(Locale.ENGLISH).replace("-", "");
		
		if (u.length() == 0) { return ""; }
		if (u.length() <= 8) { u += "00001000800000805F9B34FB"; }
		if (u.length() < 32)
		{
			StringBuilder sb = new StringBuilder(32);
			for (int i = u.length(); i < 32; i++) { sb.append('0'); }
			return sb.append(u).toString();
		}
		return u;
	}

	// Whether a UUID filter matches a service UUID.
	private static boolean uuidMatches(String uuidFilter, String serviceUuid)
	{
		return normalizeUuid(uuidFilter).equals(normalizeUuid(serviceUuid));
	}

	public String getLocalBtAddr() { return localBtAddr; }
	public String getLocalIp() { return localIp; }
	public String getLocalJarFilename() { return localJarFilename; }
	public static String getLoadedJarName()
	{
		String n = localJarFilename;
		if (n == null || n.length() == 0) { return "FreeJ2ME-Plus"; }
		int dot = n.lastIndexOf('.');
		return (dot > 0) ? n.substring(0, dot) : n;
	}

	public int getAnnouncePort() { return listenPort; }

	// Get a snapshot of currently discovered peers (for display on the
	// Netplay Dialog).
	public PeerAnnouncement[] getDiscoveredPeers()
	{
		return allPeers().toArray(new PeerAnnouncement[0]);
	}

	// Online netplay section

	private List<PeerAnnouncement> wanPeers()
	{
		WanLink wan = WanLink.getInstance();
		if (wan == null) { return Collections.emptyList(); }

		return groupRemotePeers(wan.getPeers(), wan.getServerHost(), wan.getRelayPort(),
			wan.getIdentity().getPubkey());
	}

	static List<PeerAnnouncement> groupRemotePeers(List<WanClient.Peer> rows,
		String relayHost, int relayPort, String selfPubkey)
	{
		if (rows == null || rows.isEmpty()) { return Collections.emptyList(); }

		Map<String, List<ServiceInfo>> byHost = new LinkedHashMap<String, List<ServiceInfo>>();
		Map<String, String> hostNames = new HashMap<String, String>();
		Map<String, String[]> hostJars = new HashMap<String, String[]>();

		for (WanClient.Peer row : rows)
		{
			if (row.pubkey == null || row.pubkey.equals(selfPubkey)) { continue; } // ourselves

			List<ServiceInfo> svcs = byHost.get(row.pubkey);
			if (svcs == null)
			{
				svcs = new ArrayList<ServiceInfo>();
				byHost.put(row.pubkey, svcs);
				hostNames.put(row.pubkey, row.hostName);
				hostJars.put(row.pubkey, new String[] { row.jarFilename, row.jarMD5 });
			}

			svcs.add(new ServiceInfo(row.psm, row.uuid, row.gameName, relayHost, relayPort,
				row.isL2cap, row.pubkey));
		}

		long now = System.currentTimeMillis();
		List<PeerAnnouncement> out = new ArrayList<PeerAnnouncement>(byHost.size());

		for (Map.Entry<String, List<ServiceInfo>> host : byHost.entrySet())
		{
			String pubkey = host.getKey();
			String[] jar = hostJars.get(pubkey);
			out.add(new PeerAnnouncement(wanAddress(pubkey), relayHost, relayPort,
				hostNames.get(pubkey), (jar == null) ? "" : jar[0], (jar == null) ? "" : jar[1],
				host.getValue().toArray(new ServiceInfo[0]), now, pubkey));
		}

		return out;
	}

	public static String wanAddress(String pubkey)
	{
		if (pubkey == null || pubkey.length() < 12) { return "000000000000"; }
		return pubkey.substring(0, 12).toUpperCase(Locale.ENGLISH);
	}

	private PeerAnnouncement findPeer(String addr)
	{
		String wanted = normalizeAddr(addr);
		if (wanted == null) { return null; }

		PeerAnnouncement lan = discoveredPeers.get(wanted);
		if (lan != null) { return lan; }

		for (PeerAnnouncement peer : wanPeers())
		{
			if (peer.btAddr.equals(wanted)) { return peer; }
		}
		return null;
	}

	public static String wanPubkeyOf(String addr)
	{
		NetworkTransport self = instance;
		if (self == null || addr == null) { return null; }

		String wanted = normalizeAddr(addr);
		for (PeerAnnouncement peer : self.wanPeers())
		{
			if (peer.btAddr.equals(wanted)) { return peer.pubkey; }
		}
		return null;
	}

	public static boolean isWanAddress(String addr) { return wanPubkeyOf(addr) != null; }

	// LAN peers plus internet peers, for when we want to know "everyone who's
	// there" without caring where they were actually from.
	private List<PeerAnnouncement> allPeers()
	{
		List<PeerAnnouncement> all = new ArrayList<PeerAnnouncement>(discoveredPeers.values());
		all.addAll(wanPeers());
		return all;
	}

	private boolean hasPeer(String wanted)
	{
		if (wanted == null) { return !allPeers().isEmpty(); }
		return findPeer(wanted) != null;
	}

	// Set the currently loaded JAR filename for netplay discovery.
	// This is broadcast to peers so they know which game is being played.
	public static void setLoadedJar(String jarPath, String jarMD5)
	{
		if (jarPath == null || jarPath.length() == 0)
		{
			localJarFilename = "";
			localJarMD5 = "";
		}
		else
		{
			localJarFilename = jarPath;
			localJarMD5 = (jarMD5 != null) ? jarMD5 : "";
		}
		Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "NetPlay App Info: " + localJarFilename + " [" + localJarMD5 + "]");
		NetworkTransport transport = instance;
		if (transport != null) { transport.announceNow(); }
		
		WanLink wan = WanLink.getInstance();
		if (wan != null) { wan.setLocalJar(localJarFilename, localJarMD5); } // Tell the internet side about the loaded jar too
	}

	public void shutdown()
	{
		running = false;
		if (broadcastThread != null) { broadcastThread.interrupt(); }
		if (unicastListenerThread != null) { unicastListenerThread.interrupt(); }
		if (rendezvousListenerThread != null) { rendezvousListenerThread.interrupt(); }
		if (unicastSock != null) { try { unicastSock.close(); } catch (Exception e) { } } // Ignore it
		if (rendezvousSock != null) { try { rendezvousSock.close(); } catch (Exception e) { } } // Ignore it
	}

	//
	// Helpers for DiscoveryAgent.
	//

	public boolean inquire(DiscoveryListener listener, boolean cancelled)
	{
		try
		{
			// waitForPeers probes instead of waiting for the next announcement
			// round of some peer, which used to be up to a whole announce period away.
			waitForPeers();

			// Iterate the live peer map (weakly consistent) taken now, after waiting.
			for (PeerAnnouncement peer : allPeers())
			{
				if (cancelled) { break; }
				try
				{
					RemoteDevice dev = new LanRemoteDevice(peer.btAddr, peer.friendlyName);
					DeviceClass cod = new DeviceClass(PEER_CLASS);
					listener.deviceDiscovered(dev, cod);
				}
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Error creating RemoteDevice: " + e.getMessage());
				}
			}

			listener.inquiryCompleted(DiscoveryListener.INQUIRY_COMPLETED);
			return true;
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Inquiry failed: " + e.getMessage());
			listener.inquiryCompleted(DiscoveryListener.INQUIRY_ERROR);
			return false;
		}
	}

	public List<ServiceRecord> searchServices(RemoteDevice targetDevice,
		UUID[] uuids, DiscoveryListener listener, int transId, boolean cancelled)
	{
		List<ServiceRecord> results = new ArrayList<ServiceRecord>();
		String targetAddr = normalizeAddr(targetDevice.getBluetoothAddress());

		// Services only become visible after the host's next announcement
		// following registerService(). Wait briefly for them instead of
		// failing the very first attempt.
		ServiceInfo[] services = waitForServices(targetAddr);
		if (services.length == 0)
		{
			Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "No services announced by peer " + targetAddr);
			return results;
		}

		HashSet<String> seenServices = new HashSet<String>();

		// On JSR-82, a null/empty uuids array means "all services".
		if (uuids == null || uuids.length == 0)
		{
			for (ServiceInfo svc : services)
			{
				if (cancelled) { break; }
				if (!seenServices.add((svc.isL2cap ? "L2CAP|" : "RFCOMM|") + svc.psm)) { continue; }
				
				try
				{ 
					results.add(new javax.bluetooth.impls.ServiceRecordImpl(targetDevice, svc.psm,
						new UUID(svc.uuid, svc.uuid.length() <= 8), svc.psm, svc.isL2cap, svc.serviceName));
				}
				catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Error building ServiceRecord: " + e.getMessage()); }
			}
			return results;
		}

		// Filter by requested UUIDs
		for (UUID uuid : uuids)
		{
			if (cancelled) { break; }
			String uuidStr = uuid.toString().toUpperCase(Locale.ENGLISH);

			for (ServiceInfo svc : services)
			{
				if (cancelled) { break; }
				if (!uuidMatches(uuidStr, svc.uuid)) { continue; }
				if (!seenServices.add((svc.isL2cap ? "L2CAP|" : "RFCOMM|") + svc.psm)) { continue; }

				try
				{ 
					results.add(new javax.bluetooth.impls.ServiceRecordImpl(targetDevice, svc.psm,
						new UUID(uuidStr, uuidStr.length() <= 8), svc.psm, svc.isL2cap, svc.serviceName));
				}
				catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, NetworkTransport.class.getName() + ": " + "Error building ServiceRecord: " + e.getMessage()); }
			}
		}

		return results;
	}

	// Register a service from this instance. Every subsequent announcement will
	// carry the newly offered service.
	public void registerService(int psm, String uuid, String tcpHost, int tcpPort, String serviceName, boolean isL2cap)
	{
		String proto = isL2cap ? "L2CAP" : "RFCOMM";
		localServices.put(proto + "|" + psm + "|" + uuid, new ServiceInfo(psm, uuid, serviceName, tcpHost, tcpPort, isL2cap));
		Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Service registered: " + proto + (isL2cap ? " PSM=" : " ch=") + psm + " UUID=" + uuid + " @ " + tcpHost + ":" + tcpPort);

		// Peers should learn about the new service right away instead of
		// waiting for the next periodic announcement round.
		announceNow();
	}

	// Remove a service previously registered on this instance so subsequent
	// announcements stop advertising it.
	public void unregisterService(int psm, boolean isL2cap)
	{
		boolean removed = false;
		String proto = isL2cap ? "L2CAP" : "RFCOMM";
		String prefix = proto + "|" + psm + "|"; // trailing '|' prevents "1" matching "10"
		for (java.util.Iterator<String> it = localServices.keySet().iterator(); it.hasNext(); )
		{
			if (it.next().startsWith(prefix))
			{
				it.remove();
				removed = true;
			}
		}
		if (removed)
		{
			Mobile.log(Mobile.LOG_INFO, NetworkTransport.class.getName() + ": " + "Service unregistered: " + proto + (isL2cap ? " PSM=" : " ch=") + psm);
			announceNow();
		}
	}

	// Retrieve the services offered by a discovered peer.
	public ServiceInfo[] getServices(String btAddr, String uuidFilter)
	{
		PeerAnnouncement peer = findPeer(btAddr);
		if (peer == null || peer.services == null) { return new ServiceInfo[0]; }
		if (uuidFilter == null) { return peer.services; }

		List<ServiceInfo> filtered = new ArrayList<ServiceInfo>();
		for (ServiceInfo svc : peer.services)
		{
			if (uuidMatches(uuidFilter, svc.uuid)) { filtered.add(svc); }
		}
		return filtered.toArray(new ServiceInfo[0]);
	}


	// Waits for the discovered peer to announce its offered services.
	public ServiceInfo[] waitForServices(String btAddr)
	{
		return waitForServices(btAddr, null);
	}

	// Wait for a specific service to be offered by the discovered peer.
	public ServiceInfo[] waitForServices(String btAddr, String uuidFilter)
	{
		long deadline = System.currentTimeMillis() + SERVICE_WAIT_MS;
		long lastProbeAt = 0;
		ServiceInfo[] services;

		while (true)
		{
			services = getServices(btAddr, uuidFilter);
			if (services.length > 0) { return services; }

			long now = System.currentTimeMillis();
			if (now >= deadline) { return services; }

			// Services ride along with announcements, so we also use a probe
			// to ask for a peer's current list when it has not been announced yet.
			if (now - lastProbeAt >= BROADCAST_INTERVAL_MS / 10)
			{
				lastProbeAt = now;
				sendProbe();
			}

			if (isWanAddress(btAddr))
			{
				WanLink wan = WanLink.getInstance();
				if (wan != null) { wan.refreshPeers(); }
			}

			synchronized (peerLock)
			{
				if (getServices(btAddr, uuidFilter).length == 0)
				{
					long left = deadline - System.currentTimeMillis();
					if (left > 0)
					{
						try { peerLock.wait(Math.min(left, BROADCAST_INTERVAL_MS / 10)); }
						catch (InterruptedException e)
						{ 
							Thread.currentThread().interrupt();
							return services;
						}
					}
				}
			}
		}
	}

	// Return all the currently discovered peers.
	public RemoteDevice[] getRemoteDevices()
	{
		List<RemoteDevice> devices = new ArrayList<RemoteDevice>();
		for (PeerAnnouncement peer : allPeers())
		{
			try { devices.add(new LanRemoteDevice(peer.btAddr, peer.friendlyName)); }
			catch (Exception e) { /* skip unrepresentable peer */ }
		}
		return devices.toArray(new RemoteDevice[0]);
	}

	// Wait until at least one peer gets discovered, so we don't burn cycles
	// on inquiries running against an empty peer map.
	public void waitForPeers() { waitForPeersForDevice(null); }

	// Wait until a given peer has been announced. Only really called by the
	// method above, and is a forward-looking implementation for a favorites
	// list in the Netplay Dialog, and/or presence indicators.
	public void waitForPeersForDevice(String btAddr)
	{
		String wanted = (btAddr == null) ? null : normalizeAddr(btAddr);
		long deadline = System.currentTimeMillis() + PEER_WAIT_MS;
		long lastProbeAt = 0;

		while (true)
		{
			if (hasPeer(wanted)) { return; }

			long now = System.currentTimeMillis();
			if (now >= deadline) { return; }

			if (now - lastProbeAt >= BROADCAST_INTERVAL_MS / 10)
			{
				lastProbeAt = now;
				sendProbe();
			}

			synchronized (peerLock)
			{
				if (!hasPeer(wanted))
				{
					long left = deadline - System.currentTimeMillis();
					if (left > 0)
					{
						try { peerLock.wait(Math.min(left, BROADCAST_INTERVAL_MS / 10)); }
						catch (InterruptedException e)
						{ 
							Thread.currentThread().interrupt();
							return;
						}
					}
				}
			}
		}
	}


	// Connection implementations. Here's where we handle all of the actual
	// data transfer. Where to/what to/when to/ send, that way we can kep the
	// main JSR-82 classes live entirely in the higher level, not caring for
	// ports, socket, if it's LAN or WAN, nor any of that stuff. Link is a pair
	// of endpoints between this instance and a peer.
	public static final class Link implements java.io.Closeable
	{
		private final Socket socket;
		private String peerAddress;
		private String peerName;
		public final InputStream in;
		public final OutputStream out;

		Link(Socket socket) throws IOException
		{
			this.socket = socket;
			this.socket.setTcpNoDelay(true);
			this.in = socket.getInputStream();
			this.out = socket.getOutputStream();
		}

		public String peerAddress() { return peerAddress; }
		public String peerName() { return peerName; }

		void describe(String peerAddress, String peerName)
		{
			this.peerAddress = peerAddress;
			this.peerName = peerName;
		}

		public void close()
		{
			try { socket.close(); }
			catch (IOException e) { }
		}
	}

	// ServiceListener holds the services this instance has published and
	// listens for peer connections on them.
	public final class ServiceListener
	{
		private final int id; // psm for L2CAP, channel for RFCOMM
		private final boolean isL2cap;
		private final ServerSocket listener;
		private final LinkedBlockingQueue<Link> incoming = new LinkedBlockingQueue<Link>();
		private volatile boolean closed = false;

		private ServiceListener(int id, boolean isL2cap, ServerSocket listener)
		{
			this.id = id;
			this.isL2cap = isL2cap;
			this.listener = listener;
		}

		public int getTcpPort() { return listener.getLocalPort(); }

		public Link accept() throws IOException
		{
			while (true)
			{
				if (closed) { throw new IOException("Service closed while accepting a connection"); }

				Link link;
				try { link = incoming.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS); }
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
					throw new IOException("Interrupted while accepting a connection");
				}
				if (link != null) { return link; }
			}
		}

		public synchronized void close()
		{
			if (closed) { return; }
			closed = true;

			try { listener.close(); }
			catch (IOException e) { }

			WanLink wan = WanLink.getInstance();
			if (wan != null)
			{
				wan.unregisterAcceptor(id);
				wan.removeHostedService(id);
			}

			unregisterService(id, isL2cap);
		}

		void connectTo(final String token, final String joinerPubkey, final WanLink link)
		{
			Thread connector = new Thread("Netplay-Relay-" + id)
			{
				@Override
				public void run()
				{
					try
					{
						Socket stream = link.openHostRelay(token);
						if (closed) { stream.close(); return; }

						// The server told us who is joining, so a hosted game can say where
						// it came from. It does not hand over the joiner's friendly name -
						// only hosts are listed with one - so that stays the placeholder the
						// LAN path uses too.
						Link accepted = new Link(stream);
						accepted.describe(wanAddress(joinerPubkey), null);
						incoming.put(accepted);
					}
					catch (IOException e)
					{
						Mobile.log(Mobile.LOG_WARNING, NetworkTransport.class.getName() + ": "
							+ "could not take relayed connection on " + id + ": " + e.getMessage());
					}
					catch (InterruptedException e) { Thread.currentThread().interrupt(); }
				}
			};
			connector.setDaemon(true);
			connector.start();
		}

		private void offer(Socket clientSocket)
		{
			if (closed) { try { clientSocket.close(); } catch (IOException e) { } return; }
			try { incoming.put(new Link(clientSocket)); }
			catch (IOException e) { try { clientSocket.close(); } catch (IOException ignored) { } }
			catch (InterruptedException e) { Thread.currentThread().interrupt(); }
		}
	}

	public ServiceListener publish(int id, String uuid, String serviceName, boolean isL2cap) throws IOException
	{
		ServerSocket listener = new ServerSocket(0);
		final ServiceListener service = new ServiceListener(id, isL2cap, listener);

		String name = (serviceName != null && serviceName.length() > 0) ? serviceName
			: (isL2cap ? "L2CAP_" + id : "RFCOMM_Ch_" + id);

		String wireUuid = normalizeUuid(uuid);
		registerService(id, wireUuid, getLocalIp(), listener.getLocalPort(), name, isL2cap);

		final WanLink wan = WanLink.getInstance();
		if (wan != null)
		{
			String gameName = (serviceName != null && serviceName.length() > 0) ? serviceName : getLoadedJarName();
			wan.addHostedService(id, wireUuid, listener.getLocalPort(), gameName, isL2cap);
			wan.registerAcceptor(id, new WanLink.RelayAcceptor()
			{
				public void deliver(final String token, final String joinerPubkey, final WanLink link)
				{
					service.connectTo(token, joinerPubkey, link);
				}
			});
		}

		// Fire one accept thread per published service, so a connection
		// that never completes cannot impact any of the others.
		Thread acceptThread = new Thread("Netplay-Accept-" + (isL2cap ? "psm" : "ch") + id)
		{
			@Override
			public void run()
			{
				while (!service.closed)
				{
					try { service.offer(service.listener.accept()); }
					catch (IOException e) { return; }
				}
			}
		};
		acceptThread.setDaemon(true);
		acceptThread.start();

		return service;
	}

	public Link openService(String btAddr, ServiceInfo service, int timeoutMs) throws IOException
	{
		if (service == null) { throw new IOException("No service to connect to"); }

		if (service.isWan())
		{
			WanLink wan = WanLink.getInstance();
			if (wan == null) { throw new IOException("Internet play is not available for " + btAddr); }

			String token = wan.requestJoin(service.hostPubkey, service.psm);
			if (token == null) { throw new IOException("Host " + btAddr + " did not accept the join request"); }
			return new Link(wan.openRelay(token));
		}

		Socket socket = new Socket();
		try
		{
			socket.connect(new java.net.InetSocketAddress(service.tcpHost, service.tcpPort), timeoutMs);
			return new Link(socket);
		}
		catch (IOException e)
		{
			try { socket.close(); }
			catch (IOException ignored) { }
			throw e;
		}
	}

	// Where we store the actual service and discovery data.
	public static final class ServiceInfo
	{
		public final int psm;
		public final String uuid;
		public final String serviceName;
		public final String tcpHost;
		public final int tcpPort;
		public final boolean isL2cap;
		public final String hostPubkey; // For online netplay only (LAN doesn't need a public key to begin with)

		public ServiceInfo(int psm, String uuid, String serviceName, String tcpHost, int tcpPort, boolean isL2cap)
		{
			this(psm, uuid, serviceName, tcpHost, tcpPort, isL2cap, null);
		}

		public ServiceInfo(int psm, String uuid, String serviceName, String tcpHost, int tcpPort,
			boolean isL2cap, String hostPubkey)
		{
			this.psm = psm;
			this.uuid = uuid;
			this.serviceName = serviceName;
			this.tcpHost = tcpHost;
			this.tcpPort = tcpPort;
			this.isL2cap = isL2cap;
			this.hostPubkey = hostPubkey;
		}

		public boolean isWan() { return hostPubkey != null; }
	}

	public static final class PeerAnnouncement
	{
		public final String btAddr;
		public final String ip;
		public final int port;
		public final String friendlyName;
		public final String jarFilename;
		public final String jarMD5;
		public final ServiceInfo[] services;
		public volatile long lastSeen;
		public final String pubkey; // For online netplay only (LAN doesn't need a public key to begin with)

		PeerAnnouncement(String btAddr, String ip, int port, String friendlyName, String jarFilename, String jarMD5, ServiceInfo[] services, long lastSeen)
		{
			this(btAddr, ip, port, friendlyName, jarFilename, jarMD5, services, lastSeen, null);
		}

		PeerAnnouncement(String btAddr, String ip, int port, String friendlyName, String jarFilename, String jarMD5, ServiceInfo[] services, long lastSeen, String pubkey)
		{
			this.btAddr = btAddr;
			this.ip = ip;
			this.port = port;
			this.friendlyName = friendlyName;
			this.jarFilename = (jarFilename != null) ? jarFilename : "";
			this.jarMD5 = (jarMD5 != null) ? jarMD5 : "";
			this.services = (services != null) ? services : new ServiceInfo[0];
			this.lastSeen = lastSeen;
			this.pubkey = pubkey;
		}

		public boolean isRemote() { return pubkey != null; }

		@Override
		public String toString()
		{
			return friendlyName +"(" + ip + ":" + port + ")" + (jarFilename.length() > 0 ? " — " + jarFilename + " [" + jarMD5 + "]" : "");
		}
	}

	private static final class LanRemoteDevice extends RemoteDevice
	{
		LanRemoteDevice(String address, String name) throws Exception
		{
			super(address);
			setFriendlyName(name);
		}
	}

	private static String getNonLoopbackIP()
	{
		try
		{
			java.util.Enumeration<java.net.NetworkInterface> ifaces = java.net.NetworkInterface.getNetworkInterfaces();
			if (ifaces != null)
			{
				while (ifaces.hasMoreElements())
				{
					java.net.NetworkInterface iface = ifaces.nextElement();
					if (iface.isLoopback() || !iface.isUp()) { continue; }
					java.util.Enumeration<java.net.InetAddress> addrs = iface.getInetAddresses();
					while (addrs.hasMoreElements())
					{
						java.net.InetAddress addr = addrs.nextElement();
						if (addr instanceof java.net.Inet4Address && !addr.isLoopbackAddress())
						{
							return addr.getHostAddress();
						}
					}
				}
			}
		}
		catch (Exception e) { }

		// As a last resort, try getLocalHost but don't accept its loopback
		try
		{
			String addr = java.net.InetAddress.getLocalHost().getHostAddress();
			if (!addr.startsWith("127.")) { return addr; }
		}
		catch (Exception e) { }

		return "localhost";
	}
}
