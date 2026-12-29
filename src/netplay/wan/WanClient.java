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
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

// Client control interface for the WAN netplay server, has its TCP connection
// housing its presence in the network as well as incoming announcements and
// peer listings. Actual game/app sockets are handled by RelayConnection and
// the shared JSR-82 interfaces LAN already uses.
public final class WanClient
{
	public interface Listener
	{
		void onReady();

		void onPeers(List<Peer> peers);

		void onJoinRequest(String token, String joinerPubkey, int psm);

		void onMatch(String token);

		void onDisconnected(String reason);

		void onConnectFailed(String reason);
	}

	public static final class Peer
	{
		public final String pubkey;
		public final int psm;
		public final boolean isL2cap;
		public final String uuid;
		public final String gameName;
		public final String hostName;
		public final String jarFilename;
		public final String jarMD5;

		Peer(String pubkey, int psm, String uuid, String gameName, String hostName)
		{
			this(pubkey, psm, uuid, gameName, hostName, true);
		}

		Peer(String pubkey, int psm, String uuid, String gameName, String hostName, boolean isL2cap)
		{
			this(pubkey, psm, uuid, gameName, hostName, isL2cap, "", "");
		}

		Peer(String pubkey, int psm, String uuid, String gameName, String hostName, boolean isL2cap,
			String jarFilename, String jarMD5)
		{
			this.isL2cap = isL2cap;
			this.pubkey = pubkey;
			this.psm = psm;
			this.uuid = uuid;
			this.gameName = gameName;
			this.hostName = hostName;
			this.jarFilename = (jarFilename != null) ? jarFilename : "";
			this.jarMD5 = (jarMD5 != null) ? jarMD5 : "";
		}

		public String label() { return gameName + " - " + hostName + " [" + pubkey.substring(0, 8) + "]"; }
	}

	// Roles a peer can assume on the relay, either host or joiner.
	public static final String ROLE_HOST = "H";

	public static final String ROLE_CLIENT = "C";

	private static final int PING_INTERVAL_MS = 15000;

	// Reconnect policy. The first retry is quick, because a server restart is
	// usually very quick, but after that it slows down because the server is
	// unreachable due to some other reason (network outages for example).
	private static final int CONNECT_TIMEOUT_MS = 6000;
	private static final int RECONNECT_MIN_MS = 1000;
	private static final int RECONNECT_MAX_MS = 30000;

	private volatile String host;
	private volatile boolean unresolvable;
	private volatile int controlPort;
	private volatile int relayPort;
	private final String pubkey;
	private final String name;
	private final Listener listener;

	private volatile Socket socket;
	private volatile Writer out;
	private volatile boolean running;

	private volatile int linkGeneration;

	private volatile boolean autoReconnect;
	private volatile boolean closed;
	private volatile int connectTimeoutMs = CONNECT_TIMEOUT_MS;
	private Thread reconnectThread;

	public WanClient(String host, int controlPort, int relayPort,
		String pubkey, String name, Listener listener)
	{
		this.host = host;
		this.controlPort = controlPort;
		this.relayPort = relayPort;
		this.pubkey = pubkey;
		this.name = name;
		this.listener = listener;
	}

	public boolean isConnected() { return running; }

	// Connection and authentication, IS blocking until the server answers
	// because reporting and handling failures must be synced as well. Callers
	// that cannot afford to block (e.g. the MIDlet thread) must use the
	// connectAsync() method instead.
	public void connect(int timeoutMillis) throws IOException
	{
		Socket s = new Socket();

		try
		{
			s.setTcpNoDelay(true);
			s.connect(new InetSocketAddress(host, controlPort), timeoutMillis);
			s.setSoTimeout(timeoutMillis);

			BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
			Writer w = new OutputStreamWriter(s.getOutputStream(), "UTF-8");

			send(w, sanitize("ISON " + RendezvousServer.PROTO_REV + " " + pubkey + " " + name));

			String proto = in.readLine();
			String ok = in.readLine();
			if (proto == null || !proto.startsWith("PROTO ") || ok == null || !"OK".equals(ok))
			{
				throw new IOException("server rejected ISON: " + proto + " / " + ok);
			}

			s.setSoTimeout(0);
			this.socket = s;
			this.out = w;
			this.closed = false;
			this.running = true;
			this.unresolvable = false;
			int gen = ++linkGeneration;

			startReader(in, gen);
			startPing(gen);
			if (listener != null) { listener.onReady(); }
		}
		catch (IOException e)
		{
			try { s.close(); } catch (IOException ex) { }
			this.unresolvable = (e instanceof java.net.UnknownHostException);
			throw e;
		}
	}

	// Sets whether this client can reconnect automatically once it is
	// disconnected from the server due to an outage.
	public void setAutoReconnect(boolean on)
	{
		this.autoReconnect = on;
		if (on && !running && !closed) { startReconnect(0); }
	}

	public boolean isAutoReconnect() { return autoReconnect; }

	
	// Point this client at a different server. Useful for when a host has
	// renamed itself (like WanLink, this is probably overkill, might drop it later)
	public synchronized void retarget(String newHost, int newControlPort, int newRelayPort)
	{
		host = newHost;
		controlPort = newControlPort;
		relayPort = newRelayPort;

		running = false;
		try { if (socket != null) { socket.close(); } }
		catch (IOException e) { }
		startReconnect(0);
	}

	// connect() but async, pretty much.
	public void connectAsync(int timeoutMillis)
	{
		this.connectTimeoutMs = timeoutMillis;
		this.autoReconnect = true;
		startReconnect(0);
	}

	public void close()
	{
		closed = true;
		autoReconnect = false;
		running = false;

		Thread t = reconnectThread;
		if (t != null) { t.interrupt(); }

		try
		{
			if (socket != null) { socket.close(); }
		}
		catch (IOException e) { }
	}

	private synchronized void startReconnect(final long initialDelayMs)
	{
		if (closed || reconnectThread != null) { return; }

		Thread t = new Thread(new Runnable()
		{
			public void run() { reconnectLoop(initialDelayMs); }
		}, "wan-control-reconnect");
		t.setDaemon(true);
		reconnectThread = t;
		t.start();
	}

	private void reconnectLoop(long initialDelayMs)
	{
		long delay = initialDelayMs;

		try
		{
			while (!closed && !running)
			{
				if (delay > 0)
				{
					try { Thread.sleep(delay); }
					catch (InterruptedException e) { return; }
					if (closed || running) { return; }
				}

				try
				{
					connect(connectTimeoutMs);
					return; // onReady() has already fired
				}
				catch (IOException e)
				{
					// Server is either still down or still holds our previous
					// seat and answers ERR inuse until its presence timeout
					// fires (we are the ones who went silent in that case). So
					// there is nothing to do but wait longer and retry.
					if (listener != null) { listener.onConnectFailed(e.getMessage()); }
					delay = (delay <= 0) ? RECONNECT_MIN_MS : Math.min(delay * 2, RECONNECT_MAX_MS);
				}
			}
		}
		finally
		{
			synchronized (this) { reconnectThread = null; }
		}
	}

	// Attaches this instance to a pending WAN (relay) session.
	public Socket attachRelay(String token, String role, String pubkey, int timeoutMillis) throws IOException
	{
		if (token == null || token.length() == 0) { throw new IOException("missing relay token"); }
		if (pubkey == null || pubkey.length() == 0) { throw new IOException("missing relay public key"); }

		Socket s = new Socket();
		s.setTcpNoDelay(true);

		try
		{
			s.connect(new InetSocketAddress(host, relayPort), timeoutMillis);
			OutputStream out = s.getOutputStream();
			out.write(("RELAY " + token + " " + role + " " + pubkey + "\n").getBytes("UTF-8"));
			out.flush();
		}
		catch (IOException e)
		{
			try { s.close(); }
			catch (IOException ex) { }
			throw e;
		}

		return s;
	}

	public String getHost() { return host; }
	public int getControlPort() { return controlPort; }
	public boolean isUnresolvable() { return unresolvable; }
	public int getRelayPort() { return relayPort; }

	// Control Commands

	// Asks the server to announce that this instance is hosting a service.
	public void host(int psm, String uuid, int tcpPort, String gameName, boolean isL2cap)
	{
		// The protocol travels alongside the listing because the joiner has to
		// know whether the number it is handed is a PSM or an RFCOMM channel
		// before establishing a proper connection.
		sendLine("HOST " + psm + " " + uuid + " " + tcpPort + " " + (isL2cap ? "l2cap" : "rfcomm")
			+ " " + gameName);
	}

	// Asks the server to announce that this instance is no longer hosting a service.
	public void unhost(int psm) { sendLine("UNHOST " + psm); }

	// Asks the server for a fresh peer listing
	public void list() { sendLine("LIST"); }

	// Asks the server to pair this instance with a host
	public void connect(String hostPubkey, int psm) { sendLine("CONNECT " + hostPubkey + " " + psm); }

	// Asks the server to update this instance's name on the peer list
	public void setName(String newName) { sendLine("SETNAME " + newName); }

	// Tells the server which game this instance has loaded. The name is
	// percent-encoded because it travels as a single field and MIDlet file
	// names often have spaces.
	public void setJar(String filename, String md5)
	{
		boolean hasName = (filename != null && filename.length() > 0);
		boolean hasMd5 = (md5 != null && md5.length() == 32);
		sendLine("JAR " + (hasMd5 ? md5.toLowerCase(Locale.ENGLISH) : "-")
			+ " " + (hasName ? enc(filename) : "-"));
	}

	public static String enc(String s)
	{
		if (s == null) { return "-"; }
		StringBuilder out = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++)
		{
			char c = s.charAt(i);
			if (c == '%' || c == ' ' || c == '|' || c < 0x20)
			{
				out.append('%').append(String.format("%02X", Integer.valueOf(c & 0xFF)));
			}
			else { out.append(c); }
		}
		return out.length() == 0 ? "-" : out.toString();
	}

	public static String dec(String s)
	{
		if (s == null || "-".equals(s)) { return ""; }
		StringBuilder out = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++)
		{
			char c = s.charAt(i);
			if (c == '%' && i + 2 < s.length())
			{
				try
				{
					out.append((char) Integer.parseInt(s.substring(i + 1, i + 3), 16));
					i += 2;
					continue;
				}
				catch (NumberFormatException e) { }
			}
			out.append(c);
		}
		return out.toString();
	}

	// Server stream reader
	private void startReader(final BufferedReader in, final int gen)
	{
		Thread t = new Thread(new Runnable()
		{
			public void run()
			{
				String reason = "connection closed";
				try
				{
					String line;
					while (running && (line = in.readLine()) != null)
					{ 
						if (line.startsWith("PEERS "))
						{
							int count = 0;
							try { count = Integer.parseInt(line.substring(6).trim()); }
							catch (NumberFormatException e) { } // Just skip this
				
							List<Peer> peers = new ArrayList<Peer>(count);
							for (int i = 0; i < count; i++)
							{
								String row = in.readLine();
								if (row == null) { break; } // connection has likely died mid-block
								
								Peer p = parsePeer(row);
								if (p != null) { peers.add(p); }
							}
							if (listener != null) { listener.onPeers(Collections.unmodifiableList(peers)); }
							continue;
						}
				
						if (line.startsWith("JOINREQ "))
						{
							String[] p = line.split(" ");
							if (p.length >= 3 && listener != null)
							{
								int psm = 0;
								if (p.length >= 4)
								{
									try { psm = Integer.parseInt(p[3]); }
									catch (NumberFormatException e) { psm = 0; }
								}
								listener.onJoinRequest(p[1], p[2], psm);
							}
							continue;
						}
				
						if (line.startsWith("MATCH "))
						{
							if (listener != null) { listener.onMatch(line.substring(6).trim()); }
							continue;
						}
				
						if (line.startsWith("ERR "))
						{
							// A connection error has surfaced, disconnect the line since that's
							// all our end can really do.
							if (listener != null) { listener.onDisconnected(line); }
							continue;
						}
				
						if ("OK".equals(line)) { continue; }
				
						// Ignore basically every other line type
					}
				}
				catch (IOException e) { reason = e.getMessage(); }
				finally
				{
					boolean current = (gen == linkGeneration);
					boolean wasRunning = running && current;
					if (current) { running = false; }
					try { socket.close(); } catch (IOException e) { }

					if (wasRunning && listener != null) { listener.onDisconnected(reason); }
					if (wasRunning && autoReconnect && !closed) { startReconnect(RECONNECT_MIN_MS); }
				}
			}
		}, "wan-control-reader");
		t.setDaemon(true);
		t.start();
	}

	// Starts the continuous server pinging thread
	private void startPing(final int gen)
	{
		Thread t = new Thread(new Runnable()
		{
			public void run()
			{
				while (running && gen == linkGeneration)
				{
					try { Thread.sleep(PING_INTERVAL_MS); }
					catch (InterruptedException e) { return; }
					if (running && gen == linkGeneration) { sendLine("PING"); }
				}
			}
		}, "wan-control-ping");
		t.setDaemon(true);
		t.start();
	}

	// Sends a single control protocol line, such as ERR, PING, HOST, etc.
	private void sendLine(String line)
	{
		synchronized (this)
		{
			if (!running || out == null) { return; }
			send(out, sanitize(line));
		}
	}

	// Folds CR/LF to spaces so a value cannot start a new protocol line.
	static String sanitize(String v)
	{
		if (v == null) { return null; }
		if (v.indexOf('\n') < 0 && v.indexOf('\r') < 0) { return v; }
		return v.replace('\r', ' ').replace('\n', ' ');
	}

	// Sends a string of control commands to the output (in this case, the relay)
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

	// Parses a peer's info from its info string ("pubkey psm uuid proto [gameName | hostName]")
	private static Peer parsePeer(String row)
	{
		int nameBar = row.lastIndexOf(" | ");
		if (nameBar < 0) { return null; }
		String hostName = row.substring(nameBar + 3);
		int jarBar = row.lastIndexOf(" | ", nameBar - 1);
		if (jarBar < 0) { return null; }
		String jarField = row.substring(jarBar + 3, nameBar);
		String left = row.substring(0, jarBar);

		String jarMD5 = jarField, jarName = "";
		int sp = jarField.indexOf(' ');
		if (sp > 0)
		{
			jarMD5 = jarField.substring(0, sp);
			jarName = dec(jarField.substring(sp + 1));
		}
		if ("-".equals(jarMD5)) { jarMD5 = ""; }

		String[] f = left.split(" ", 5);
		if (f.length < 4) { return null; }
		int psm;
		try { psm = Integer.parseInt(f[1]); }
		catch (NumberFormatException e) { return null; }

		return new Peer(f[0], psm, f[2], f[4], hostName, "l2cap".equals(f[3]), jarName, jarMD5);
	}
}
