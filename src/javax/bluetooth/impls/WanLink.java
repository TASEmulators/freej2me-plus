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
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import netplay.wan.DeviceIdentity;
import netplay.wan.WanClient;

import org.recompile.mobile.Mobile;

// Online Netplay's gateway. Same things the JSR82-over-LAN code does there, is
// also done here (hosting services, discovery, connection, etc). This pretty
// much just extends the Netplay capability from LAN-only to WAN as well.
public final class WanLink
{
	private static volatile WanLink instance;

	private static final int JOIN_TIMEOUT_MS = 8000;

	private final WanClient client;
	private final DeviceIdentity identity;

	private final Map<Integer, HostedService> hosted = new HashMap<Integer, HostedService>();
	private final Map<Integer, RelayAcceptor> acceptors = new HashMap<Integer, RelayAcceptor>();

	private volatile List<WanClient.Peer> peers = new ArrayList<WanClient.Peer>();

	// Join requests are synchronized, a joiner can only connect to one host at
	// a time anyway, and this minimizes random concurrency issues.
	private final Object joinLock = new Object();
	private volatile JoinWaiter pendingJoin;

	private volatile boolean disconnectWarned;
	private volatile String localJarName = "";
	private volatile String localJarMD5 = "";
	private String unresolvableWarned;

	private WanLink(DeviceIdentity identity, String serverHost, int controlPort, int relayPort)
	{
		this.identity = identity;
		this.client = new WanClient(serverHost, controlPort, relayPort, identity.getPubkey(),
			System.getProperty("mobile.bt.name", "FreeJ2ME-Plus"), listener);
	}

	private final WanClient.Listener listener = new WanClient.Listener()
	{
		public void onReady()
		{
			unresolvableWarned = null;
			republish();
			pushJar();
		}

		public void onPeers(List<WanClient.Peer> list) { peers = list; }

		public void onJoinRequest(String token, String joinerPubkey, int psm)
		{
			handleJoinRequest(token, joinerPubkey, psm);
		}

		public void onMatch(String token) { handleMatch(token); }

		public void onDisconnected(String reason)
		{
			// Drop the stale listing since we can't connect to any.
			peers = Collections.emptyList();
			failPendingJoin();
			disconnectWarned = false;

			Mobile.log(Mobile.LOG_WARNING, WanLink.class.getName() + "[WAN] control connection lost: " + reason
				+ (client.isAutoReconnect() ? " (reconnecting)" : ""));
		}

		public void onConnectFailed(String reason)
		{
			// If the name's not resolvable, just forget about it, the user is
			// the one that should set the proper address.
			if (client.isUnresolvable())
			{
				String host = client.getHost();
				Mobile.log(host.equals(unresolvableWarned) ? Mobile.LOG_DEBUG : Mobile.LOG_WARNING,
					WanLink.class.getName() + "[WAN] cannot resolve " + host + " (retrying, LAN-only for now)");
				unresolvableWarned = host;
				disconnectWarned = true;
				return;
			}
			
			byte level = disconnectWarned ? Mobile.LOG_DEBUG : Mobile.LOG_WARNING;
			disconnectWarned = true;

			Mobile.log(level, WanLink.class.getName() + "[WAN] could not reach rendezvous server: " + reason
				+ " (retrying, LAN-only for now)");
		}
	};

	public static WanLink getInstance() { return instance; }

	// Is true whenever the relay address is configured and networking is enabled on the
	// emulator. (so yes, it returns false by default in FJ2ME+ because networking is disabled
	// by default on it)
	public static boolean isConfigured()
	{
		String spec = System.getProperty("mobile.bt.rendezvous", null);
		if (spec == null || spec.length() == 0) { return false; }
		return !"deny".equalsIgnoreCase(System.getProperty("mobile.bt.wan"));
	}

	// Initializes the WAN link after the relay address is configured. Not necessary
	// at all for LAN play so this failing is not an issue for it.
	public static synchronized WanLink init(DeviceIdentity identity)
	{
		if (instance != null) { return instance; }

		// If networking is disabled or rendezvous configuration failed, disable
		// the WAN capability entirely
		if (!Mobile.enableNetworking || !isConfigured()) { return null; }

		String spec = System.getProperty("mobile.bt.rendezvous");

		// host[:controlPort[:relayPort]]
		String[] parts = spec.split(":");
		int control = 47260;
		int relay = 47261;
		try
		{
			if (parts.length >= 2) { control = Integer.parseInt(parts[1]); }
			if (parts.length >= 3) { relay = Integer.parseInt(parts[2]); }
		}
		catch (NumberFormatException e) { } // Keep defaults

		WanLink link = new WanLink(identity, parts[0], control, relay);
		instance = link;
		link.disconnectWarned = false; // Only the first failure gets notified
		Mobile.log(Mobile.LOG_INFO, WanLink.class.getName() + "[WAN] connecting to " + parts[0] + ":" + control);
		link.client.connectAsync(6000);
		return link;
	}

	// Re-announce everything we had registered before the connection dropped.
	private void republish()
	{
		List<HostedService> all;
		synchronized (hosted) { all = new ArrayList<HostedService>(hosted.values()); }

		for (HostedService s : all)
		{
			client.host(s.psm, s.uuid, s.tcpPort, s.gameName, s.isL2cap);
		}
		client.list();

		if (!all.isEmpty())
		{
			Mobile.log(Mobile.LOG_INFO, WanLink.class.getName() + "[WAN] re-published " + all.size() + " hosted service(s)");
		}
	}

	// Release anybody waiting on a MATCH if/when the link dies.
	private void failPendingJoin()
	{
		JoinWaiter waiter = pendingJoin;
		if (waiter == null) { return; }

		synchronized (waiter)
		{
			waiter.failed = true;
			waiter.notifyAll();
		}
	}

	// Publish a service to the server so it shows up in other instances' dialogs.
	public void addHostedService(int psm, String uuid, int tcpPort, String gameName, boolean isL2cap)
	{
		HostedService s = new HostedService(psm, uuid, tcpPort, gameName, isL2cap);
		synchronized (hosted) { hosted.put(Integer.valueOf(psm), s); }
		client.host(s.psm, s.uuid, s.tcpPort, s.gameName, isL2cap);
		client.list(); // so our listing is made current for everybody else
	}

	public void removeHostedService(int psm)
	{
		synchronized (hosted) { hosted.remove(Integer.valueOf(psm)); }
		client.unhost(psm);
	}

	// Register the Notifier that will accept relayed connections on this psm.
	public void registerAcceptor(int psm, RelayAcceptor acceptor)
	{
		synchronized (acceptors) { acceptors.put(Integer.valueOf(psm), acceptor); }
	}

	// Unregister the Notifier currently registered on this psm
	public void unregisterAcceptor(int psm)
	{
		synchronized (acceptors) { acceptors.remove(Integer.valueOf(psm)); }
	}

	// We got a join request and the relay sends the psm that the joiner is
	// connecting to so that we can route it properly.
	private void handleJoinRequest(String token, String joinerPubkey, int psm)
	{
		RelayAcceptor acceptor = null;
		synchronized (acceptors)
		{
			if (psm > 0) { acceptor = acceptors.get(Integer.valueOf(psm)); }

			if (acceptor == null && acceptors.size() == 1)
			{
				Iterator<RelayAcceptor> it = acceptors.values().iterator();
				acceptor = it.hasNext() ? it.next() : null;
			}
		}

		if (acceptor == null)
		{
			Mobile.log(Mobile.LOG_WARNING, WanLink.class.getName() + "[WAN] join request for psm " + psm + " that we do not host; ignoring");
			return;
		}

		Mobile.log(Mobile.LOG_INFO, WanLink.class.getName() + "[WAN] accepting join on psm " + psm);
		acceptor.deliver(token, joinerPubkey, this);
	}

	// Asks the server to pair this instance with a host, then blocks/waits
	// for the relay token. Returns either the token itself, or null if the
	// connection timed out.
	public String requestJoin(String hostPubkey, int psm) throws IOException
	{
		JoinWaiter waiter = new JoinWaiter();
		synchronized (joinLock)
		{
			pendingJoin = waiter;
			try
			{
				client.connect(hostPubkey, psm);
				synchronized (waiter)
				{
					long deadline = System.currentTimeMillis() + JOIN_TIMEOUT_MS;
					while (waiter.token == null && !waiter.failed)
					{
						long left = deadline - System.currentTimeMillis();
						if (left <= 0) { break; }
						try { waiter.wait(left); }
						catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
					}
				}
			}
			finally { pendingJoin = null; }
		}
		return waiter.token;
	}

	private void handleMatch(String token)
	{
		JoinWaiter waiter = pendingJoin;
		if (waiter == null) { return; }
		synchronized (waiter)
		{
			waiter.token = token;
			waiter.notifyAll();
		}
	}

	public Socket openRelay(String token) throws IOException
	{
		return client.attachRelay(token, WanClient.ROLE_CLIENT, identity.getPubkey(), JOIN_TIMEOUT_MS);
	}

	public Socket openHostRelay(String token) throws IOException
	{
		return client.attachRelay(token, WanClient.ROLE_HOST, identity.getPubkey(), JOIN_TIMEOUT_MS);
	}

	public List<WanClient.Peer> getPeers() { return peers; }
	public String getServerHost() { return client.getHost(); }
	public int getControlPort() { return client.getControlPort(); }
	public boolean isUnresolvable() { return client.isUnresolvable(); }
	public int getRelayPort() { return client.getRelayPort(); }
	public DeviceIdentity getIdentity() { return identity; }
	public boolean isConnected() { return client.isConnected(); }

	// Rename ourselves on the server, after the user edits the device name on the dialog.
	public void rename(String newName) { client.setName(newName); }

	// What this instance has loaded, published to the server so other players
	// are told which build of the game is being hosted.
	public void setLocalJar(String filename, String md5)
	{
		localJarName = (filename != null) ? filename : "";
		localJarMD5 = (md5 != null) ? md5 : "";
		pushJar();
	}

	private void pushJar()
	{
		if (!client.isConnected()) { return; }
		client.setJar(localJarName, localJarMD5);
	}

	// Ask for a fresh peer listing
	public void refreshPeers() { client.list(); }

	// Check if the specified relay address is a valid
	// 'host[:controlPort[:relayPort]]' string, returning null if it is,
	// and the reason it isn't otherwise (gets logged in the console for debug)
	public static String checkSpec(String spec)
	{
		if (spec == null) { return "no address"; }
		if (spec.length() == 0) { return null; }

		String[] parts = spec.split(":", -1);
		if (parts.length > 3) { return "too many fields"; }

		String host = parts[0];
		if (host.length() == 0 || host.length() > 255) { return "bad host"; }
		for (int i = 0; i < host.length(); i++)
		{
			char c = host.charAt(i);
			boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
				|| (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_';
			if (!ok) { return "bad host"; }
		}

		for (int i = 1; i < parts.length; i++)
		{
			if (!isPort(parts[i])) { return "bad port"; }
		}
		return null;
	}

	private static boolean isPort(String s)
	{
		if (s.length() == 0 || s.length() > 5) { return false; }
		int value = 0;
		for (int i = 0; i < s.length(); i++)
		{
			char c = s.charAt(i);
			if (c < '0' || c > '9') { return false; }
			value = (value * 10) + (c - '0');
		}
		return value >= 1 && value <= 65535;
	}

	// Move this link to another server. Useful for when a host wants to move
	// from a relay to another without closing itself (maybe a bit overkill
	// though)
	public void retarget(String spec)
	{
		String problem = checkSpec(spec);
		if (problem != null)
		{
			Mobile.log(Mobile.LOG_WARNING, WanLink.class.getName() + "[WAN] not moving to " + spec + ": " + problem);
			return;
		}

		String[] parts = spec.split(":");
		int control = 47260;
		int relay = 47261;
		try
		{
			if (parts.length >= 2) { control = Integer.parseInt(parts[1]); }
			if (parts.length >= 3) { relay = Integer.parseInt(parts[2]); }
		}
		catch (NumberFormatException e) { } // Just like init(), keep defaults

		client.retarget(parts[0], control, relay);
		Mobile.log(Mobile.LOG_INFO, WanLink.class.getName() + "[WAN] moving to " + parts[0] + ":" + control);
	}

	public void shutdown()
	{
		client.close();
		instance = null;
	}

	private static final class HostedService
	{
		final int psm;
		final String uuid;
		final int tcpPort;
		final String gameName;
		final boolean isL2cap;

		HostedService(int psm, String uuid, int tcpPort, String gameName, boolean isL2cap)
		{
			this.psm = psm;
			this.uuid = uuid;
			this.tcpPort = tcpPort;
			this.gameName = gameName;
			this.isL2cap = isL2cap;
		}
	}

	private static final class JoinWaiter
	{
		String token;
		boolean failed;
	}

	// Used to tell a notifier that a relayed stream is waiting for it.
	public interface RelayAcceptor
	{
		void deliver(String token, String joinerPubkey, WanLink link);
	}
}
