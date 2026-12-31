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
package netplay.wan;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Minimal rendezvous and relay server for FreeJ2ME-Plus netplay, as well as any
// other J2ME emulator implementing this spec. Pretty basic, no account system
// or whatever, instances just create their key pairs and use them to connect
// to others in the server list. Using this is as simple as:
// java netplay.wan.RendezvousServer [--control 47260] [--relay 47261] [--max-relays 255] [--quiet]
public final class RendezvousServer
{
	// This implementation's current protocol revision (simple way of gating older
	// implementations out entirely in case of breaking changes).
	static final int PROTO_REV = 1;

	// A device that remains silent for this long is treated as gone. Often the
	// case by a disconnect or a session end, so another instance may take its
	// slot later.
	private static final long DEV_TIMEOUT_MS = 30000;

	// How long an unclaimed relay session may sit around before it is dropped.
	private static final long SESSION_TTL_MS = 30000;

	// How often the session cleaner runs.
	private static final long SESSION_CLEAN_MS = 10000;

	private static final java.security.SecureRandom TOKEN_RANDOM = new java.security.SecureRandom();

	private final int controlPort;
	private final int relayPort;
	private final int maxRelays;
	private final boolean quiet;

	private final Map<String, Device> devices = new ConcurrentHashMap<String, Device>();
	private final Map<String, Session> sessions = new ConcurrentHashMap<String, Session>();

	public RendezvousServer(int controlPort, int relayPort, int maxRelays, boolean quiet)
	{
		this.controlPort = controlPort;
		this.relayPort = relayPort;
		this.maxRelays = maxRelays;
		this.quiet = quiet;
	}

	public static void main(String[] args) throws Exception
	{
		int control = 47260, relay = 47261, maxRelays = 255;
		boolean quiet = false;
		for (int i = 0; i < args.length; i++)
		{
			if ("--control".equals(args[i])) { control = Integer.parseInt(args[++i]); }
			else if ("--relay".equals(args[i])) { relay = Integer.parseInt(args[++i]); }
			else if ("--max-relays".equals(args[i])) { maxRelays = Integer.parseInt(args[++i]); }
			else if ("--quiet".equals(args[i])) { quiet = true; }
		}
		new RendezvousServer(control, relay, maxRelays, quiet).run();
	}

	public void run() throws IOException
	{
		log("control on " + controlPort + ", relay on " + relayPort
			+ ", max concurrent relays " + maxRelays);

		Thread relayAcceptor = new Thread(new Runnable()
		{
			public void run() { acceptRelays(); }
		}, "relay-accept");
		relayAcceptor.setDaemon(true);
		relayAcceptor.start();

		Thread sessionCleaner = new Thread(new Runnable()
		{
			public void run()
			{
				while (true)
				{
					try { Thread.sleep(SESSION_CLEAN_MS); }
					catch (InterruptedException e) { return; }
					dropSessions();
				}
			}
		}, "session-cleaner");
		sessionCleaner.setDaemon(true);
		sessionCleaner.start();

		ServerSocket server = new ServerSocket();
		server.setReuseAddress(true);
		server.bind(new InetSocketAddress(controlPort));

		while (true)
		{
			final Socket sock = server.accept();
			Thread t = new Thread(new Runnable()
			{
				public void run() { handleControl(sock); }
			}, "control");
			t.setDaemon(true);
			t.start();
		}
	}

	private void handleControl(Socket sock)
	{
		Device dev = null;
		try
		{
			sock.setTcpNoDelay(true);
			sock.setSoTimeout((int) DEV_TIMEOUT_MS); // presence timeout
			BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), "UTF-8"));
			Writer out = new OutputStreamWriter(sock.getOutputStream(), "UTF-8");

			String online = in.readLine();
			if (online == null) { return; }

			String[] h = online.split(" ", 4);
			if (h.length < 4 || !"ISON".equals(h[0]))
			{
				err(out, "badproto", "expected ISON");
				return;
			}
			int proto;
			try { proto = Integer.parseInt(h[1]); } catch (Exception e) { proto = -1; }
			if (proto != PROTO_REV)
			{
				err(out, "badproto", "this server uses protocol version " + PROTO_REV);
				return;
			}
			String pubkey = h[2].toLowerCase();
			if (!isHex(pubkey, 32))
			{
				err(out, "badauth", "pubkey must be 32 hex chars");
				return;
			}

			// The public key by itself isn't a credential, so a basic way to prevent
			// an instance from kicking another with the same public key is to drop the
			// new instance by default, and only drop the older instance if it has been
			// silent for a while.
			Device prev = devices.get(pubkey);
			if (prev != null && (System.currentTimeMillis() - prev.lastSeen) < DEV_TIMEOUT_MS)
			{
				err(out, "inuse", "that identity is already online");
				return;
			}

			dev = new Device(pubkey, h[3], sock, out, remoteOf(sock));
			devices.put(pubkey, dev);
			if (prev != null) { prev.close(); } // the previous holder went silent, take its slot

			send(out, "PROTO " + PROTO_REV);
			send(out, "OK");
			log("up   " + dev.label());

			String line;
			while ((line = in.readLine()) != null)
			{
				dev.lastSeen = System.currentTimeMillis();

				if (!dispatch(dev, line))
				{
					break;
				}
			}
		}
		catch (java.io.IOException e) // connection reset/timeout/EOF
		{
			log("connection closed: " + e.getMessage());
		}
		catch (RuntimeException e) // this one is an actual bug, log it.
		{
			log("connection failed: " + e);
			if (!quiet) { e.printStackTrace(); }
		}
		finally
		{
			if (dev != null)
			{
				devices.remove(dev.pubkey, dev);
				dev.close();
				log("down " + dev.label());
			}
			try { sock.close(); } catch (Exception e) { }
		}
	}

	// Returning false here can be used as an indicator that the connection should be closed
	private boolean dispatch(Device dev, String line)
	{
		String[] p = line.split(" ", 3);
		String cmd = p[0];

		if ("PING".equals(cmd)) { send(dev.out, "PONG"); return true; }

		if ("SETNAME".equals(cmd))
		{
			if (p.length >= 2) { dev.name = line.substring("SETNAME ".length()); }
			return true;
		}

		if ("HOST".equals(cmd))
		{
			// HOST <psm> <uuid> <tcpPort> <proto> <gameName>
			String[] f = line.split(" ", 6);
			if (f.length < 6) { err(dev.out, "protocol", "HOST needs 5 arguments"); return true; }
			int psm;
			int tcpPort;
			try
			{
				psm = Integer.parseInt(f[1]);
				tcpPort = Integer.parseInt(f[3]);
			}
			catch (NumberFormatException e) { err(dev.out, "protocol", "HOST psm/port must be numbers"); return true; }
			String uuid = f[2].toLowerCase();
			if (!isHex(uuid, 32)) { err(dev.out, "protocol", "HOST uuid must be 32 hex chars"); return true; }

			boolean isL2cap = "l2cap".equals(f[4]);
			String gameName = f[5];

			dev.services.put(Integer.valueOf(psm), new Service(psm, uuid, tcpPort, gameName, isL2cap));
			send(dev.out, "OK"); // device registration is now visible to peers
			log("host " + dev.label() + " " + (isL2cap ? "psm=" : "ch=") + psm + " \"" + gameName + "\"");
			return true;
		}

		if ("UNHOST".equals(cmd))
		{
			if (p.length >= 2)
			{
				try { dev.services.remove(Integer.valueOf(Integer.parseInt(p[1]))); }
				catch (NumberFormatException e) { }
			}
			send(dev.out, "OK");
			return true;
		}

		if ("LIST".equals(cmd))
		{
			List<String> rows = new ArrayList<String>();
			for (Device d : devices.values())
			{
				if (d == dev) { continue; }
				for (Service s : d.services.values())
				{
					rows.add(d.pubkey + " " + s.psm + " " + s.uuid + " "
						+ (s.isL2cap ? "l2cap" : "rfcomm") + " " + s.gameName
						+ " | " + (d.jarMD5.length() == 0 ? "-" : d.jarMD5)
						+ " " + (d.jarName.length() == 0 ? "-" : WanClient.enc(d.jarName))
						+ " | " + d.name);
				}
			}
			send(dev.out, "PEERS " + rows.size());
			for (String r : rows) { send(dev.out, r); }
			return true;
		}

		// The jar this instance has loaded. So that WAN is as robust as LAN in
		// how it shows an instance's currently loaded jar and MD5.
		if ("JAR".equals(cmd))
		{
			if (p.length < 2) { err(dev.out, "protocol", "JAR needs an md5"); return true; }
			String md5 = p[1].toLowerCase(Locale.ENGLISH);
			
			if (!"-".equals(md5) && !isHex(md5, 32)) { err(dev.out, "protocol", "JAR md5 must be 32 hex chars"); return true; }
			String name = (p.length < 3) ? "" : WanClient.dec(p[2]);
			if (name.length() > 120) { name = name.substring(0, 120); }
			dev.jarMD5 = "-".equals(md5) ? "" : md5;
			dev.jarName = name;
			send(dev.out, "OK");
			return true;
		}

		if ("CONNECT".equals(cmd))
		{
			if (p.length < 3) { err(dev.out, "protocol", "CONNECT needs pubkey and psm"); return true; }
			String hostKey = p[1].toLowerCase();
			int psm;
			try { psm = Integer.parseInt(p[2]); }
			catch (NumberFormatException e) { err(dev.out, "protocol", "CONNECT psm must be a number"); return true; }

			Device host = devices.get(hostKey);
			if (host == null || !host.services.containsKey(Integer.valueOf(psm)))
			{
				err(dev.out, "notfound", "host or psm not available");
				return true;
			}
			
			// Reclaim any abandoned sockets before deciding we are full.
			dropSessions();

			if (sessions.size() >= maxRelays)
			{
				err(dev.out, "ratelimit", "relay capacity reached");
				return true;
			}

			String token = newToken();
			Session s = new Session(token, host, dev, psm);
			sessions.put(token, s);
			send(dev.out, "MATCH " + token);
			// The psm goes as part of the request, because a host that
			// publishes more than one service can route the stream to the
			// right notifier.
			host.send("JOINREQ " + token + " " + dev.pubkey + " " + psm);
			log("match " + token + " " + dev.label() + " -> " + host.label() + " psm=" + psm);
			return true;
		}

		err(dev.out, "unknown", "unrecognised command: " + cmd);
		return true;
	}

	// Drops relay sessions nobody claimed, releasing their resources and sockets.
	private void dropSessions()
	{
		long now = System.currentTimeMillis();

		for (Session s : sessions.values())
		{
			if ((now - s.createdAt) < SESSION_TTL_MS) { continue; }

			if (sessions.remove(s.token, s))
			{
				s.close();
				log("expire " + s.token);
			}
		}
	}

	private void acceptRelays()
	{
		try
		{
			ServerSocket server = new ServerSocket();
			server.setReuseAddress(true);
			server.bind(new InetSocketAddress(relayPort));
			while (true)
			{
				final Socket sock = server.accept();
				Thread t = new Thread(new Runnable()
				{
					public void run() { handleRelay(sock); }
				}, "relay");
				t.setDaemon(true);
				t.start();
			}
		}
		catch (IOException e)
		{
			log("relay acceptor failed: " + e.getMessage());
		}
	}

	private void handleRelay(Socket sock)
	{
		try
		{
			sock.setTcpNoDelay(true);
			sock.setSoTimeout(30000); // waiting for the other instances

			String header = readLine(sock.getInputStream(), 256);
			if (header == null) { sock.close(); return; }

			String[] h = header.split(" ");
			if (h.length < 4 || !"RELAY".equals(h[0]))
			{
				sock.close();
				return;
			}

			Session s = sessions.get(h[1]);
			if (s == null)
			{
				sock.close();
				return;
			}

			boolean isHost = "H".equals(h[2]);
			String expected = isHost ? s.host.pubkey : s.joiner.pubkey;
			if (h.length >= 4 && !expected.equals(h[3].toLowerCase()))
			{
				err(sock, "badauth");
				return;
			}

			Socket other = isHost ? s.attachHost(sock) : s.attachJoiner(sock);

			// Wait until the netplay partner has arrived
			if (other == null) { return; }

			// Any others that arrive after get spliced by this thread
			sessions.remove(h[1]);
			sock.setSoTimeout(0);
			other.setSoTimeout(0);
			log("relay " + h[1] + " " + s.host.label() + " <-> " + s.joiner.label());
			splice(sock, other);
		}
		catch (Exception e)
		{
			try { sock.close(); }
			catch (Exception ex) { }
		}
	}

	private void splice(final Socket a, final Socket b)
	{
		Runnable one = new Runnable()
		{
			public void run() { pump(a, b); }
		};
		Thread t = new Thread(one, "relay-pump");
		t.setDaemon(true);
		t.start();
		pump(b, a);
		try { t.join(1000); }
		catch (InterruptedException e) { }
	}

	private void pump(Socket from, Socket to)
	{
		byte[] buf = new byte[8192];
		try
		{
			java.io.InputStream in = from.getInputStream();
			java.io.OutputStream out = to.getOutputStream();
			int n;
			while ((n = in.read(buf)) > 0)
			{
				out.write(buf, 0, n);
				out.flush();
			}
		}
		catch (IOException e) { } // Peer has vanished
		finally
		{
			try { from.close(); }
			catch (Exception e) { }
			
			try { to.close(); }
			catch (Exception e) { }
		}
	}

	private static String readLine(java.io.InputStream in, int max) throws IOException
	{
		StringBuilder sb = new StringBuilder(64);
		int b;
		while ((b = in.read()) != -1)
		{
			if (b == '\n') { return sb.toString(); }
			if (b == '\r') { continue; }
			if (sb.length() >= max) { return null; }
			sb.append((char) b);
		}
		return (sb.length() == 0) ? null : sb.toString();
	}

	private static String remoteOf(Socket s)
	{
		return (s.getInetAddress() == null) ? "?" : s.getInetAddress().getHostAddress();
	}

	private static boolean isHex(String s, int len)
	{
		if (s == null || s.length() != len) { return false; }
		for (int i = 0; i < len; i++)
		{
			char c = s.charAt(i);
			boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
			if (!ok) { return false; }
		}
		return true;
	}

	private static String newToken()
	{
		byte[] raw = new byte[16];
		TOKEN_RANDOM.nextBytes(raw);

		StringBuilder sb = new StringBuilder(raw.length * 2);
		for (byte b : raw) { sb.append("0123456789abcdef".charAt((b >> 4) & 0xF)).append("0123456789abcdef".charAt(b & 0xF)); }
		return sb.toString();
	}

	private static void send(Writer out, String line)
	{
		try
		{
			out.write(line);
			out.write("\n");
			out.flush();
		}
		catch (IOException e) { }
	}

	private static void err(Socket sock, String code)
	{
		try
		{
			java.io.OutputStream o = sock.getOutputStream();
			o.write(("ERR " + code + "\n").getBytes("UTF-8"));
			o.flush();
		}
		catch (IOException e) { }
		
		try { sock.close(); }
		catch (IOException e) { }
	}

	private static void err(Writer out, String code, String message)
	{
		send(out, "ERR " + code + " " + message);
	}

	private void log(String msg)
	{
		// Mobile.log here doesn't make much sense, the server won't be FreeJ2ME-Plus itself.
		if (!quiet) { System.out.println("[" + stamp() + "] " + msg); }
	}

	static String stamp()
	{
		java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm:ss");
		return f.format(new java.util.Date());
	}


	private static final class Service
	{
		final int psm;
		final String uuid;
		final int tcpPort;
		final String gameName;
		final boolean isL2cap;
		Service(int psm, String uuid, int tcpPort, String gameName, boolean isL2cap)
		{
			this.psm = psm; this.uuid = uuid; this.tcpPort = tcpPort;
			this.gameName = gameName; this.isL2cap = isL2cap;
		}
	}

	private static final class Device
	{
		final String pubkey;
		volatile String name;
		volatile String jarMD5 = "";
		volatile String jarName = "";
		volatile long lastSeen = System.currentTimeMillis();
		final Socket sock;
		final Writer out;
		final String remote;
		final Map<Integer, Service> services = new ConcurrentHashMap<Integer, Service>();

		Device(String pubkey, String name, Socket sock, Writer out, String remote)
		{
			this.pubkey = pubkey; this.name = name; this.sock = sock; this.out = out; this.remote = remote;
		}

		void send(String line) { RendezvousServer.send(out, line); }
		String label() { return pubkey.substring(0, 8) + " \"" + name + "\" " + remote; }
		void close()
		{ 
			try { sock.close(); }
			catch (Exception e) { }
		}
	}

	private static final class Session
	{
		final String token;
		final Device host;
		final Device joiner;
		final int psm;
		final long createdAt = System.currentTimeMillis();
		private Socket hostSock;
		private Socket joinerSock;

		Session(String token, Device host, Device joiner, int psm)
		{
			this.token = token; this.host = host; this.joiner = joiner; this.psm = psm;
		}

		synchronized Socket attachHost(Socket s) { hostSock = s; return joinerSock; }
		synchronized Socket attachJoiner(Socket s) { joinerSock = s; return hostSock; }

		synchronized void close()
		{
			try { if (hostSock != null) { hostSock.close(); } }
			catch (Exception e) { }
			try { if (joinerSock != null) { joinerSock.close(); } }
			catch (Exception e) { }
		}
	}
}
