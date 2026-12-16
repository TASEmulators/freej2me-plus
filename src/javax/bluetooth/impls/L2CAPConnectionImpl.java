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

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.bluetooth.L2CAPConnection;
import javax.bluetooth.RemoteDevice;

public class L2CAPConnectionImpl implements L2CAPConnection
{
	public final String url;
	public final int mode;
	public final String remoteAddress;
	public final int psm;
	public final Map<String, String> params;

	private final int receiveMtu;
	private final int transmitMtu;
	private RemoteDevice remoteDevice;

	private Socket socket;
	private DataInputStream in;
	private DataOutputStream out;
	private volatile boolean closed = false;

	public L2CAPConnectionImpl(String url, int mode) throws IOException
	{ 
		this(url, mode, null, null);
	}

	// Package/LAN constructor used when accepting a client socket on the server side
	public L2CAPConnectionImpl(String url, int mode, Socket acceptedSocket, RemoteDevice remoteDevice)
		throws IOException
	{
		if (url == null || !url.startsWith("btl2cap://")) { throw new IllegalArgumentException("Invalid btl2cap URL: " + url); }
		
		this.url = url;
		this.mode = mode;

		RemoteURL remote = parseUrl(url);
		if (remote.isServer)
			{ throw new IllegalArgumentException("L2CAPConnection requires a client btl2cap://<addr>:<psm> URL"); }

		this.remoteAddress = remote.target;
		this.psm = parsePsm(remote.idPart);
		this.params = remote.params;

		int reqRecvMtu = getIntParam("receivemtu", DEFAULT_MTU, params);
		int reqTxMtu = getIntParam("transmitmtu", DEFAULT_MTU, params);
		this.receiveMtu = Math.max(MINIMUM_MTU, reqRecvMtu);
		this.transmitMtu = Math.max(MINIMUM_MTU, reqTxMtu);

		if (acceptedSocket != null)
		{
			this.remoteDevice = remoteDevice;
			attachSocket(acceptedSocket);
		}
		else
		{
			this.remoteDevice = remoteDevice;
			connectToPeer(NetworkTransport.SERVICE_WAIT_MS);
		}
	}

	private void connectToPeer(int timeoutMs) throws IOException
	{
		NetworkTransport transport = NetworkTransport.getInstance();
		if (transport == null)
		{
			throw new IOException("Bluetooth LAN transport is not available");
		}

		// Wait a bit since the peer's services may not have been announced yet
		NetworkTransport.ServiceInfo[] services = transport.waitForServices(remoteAddress);
		NetworkTransport.ServiceInfo targetService = null;
		for (NetworkTransport.ServiceInfo svc : services)
		{
			if (svc.isL2cap && svc.psm == this.psm) { targetService = svc; break; }
		}

		if (targetService == null)
			{ throw new IOException("No service with PSM " + psm + " found on " + remoteAddress); }

		Socket sock = new Socket();
		try
		{
			sock.connect(new InetSocketAddress(targetService.tcpHost, targetService.tcpPort), timeoutMs);
			try { this.remoteDevice = new NetplayRemoteDevice(remoteAddress, "Peer"); }
			catch (Exception e) { throw new IOException("Failed to create RemoteDevice", e); }
			attachSocket(sock);
		}
		catch (IOException e)
		{
			try { sock.close(); }
			catch (IOException ex) { } // Ignore it
			
			throw new IOException("Failed to connect to " + targetService.tcpHost + ":" + targetService.tcpPort, e);
		}
	}

	private void attachSocket(Socket sock) throws IOException
	{
		this.socket = sock;
		this.socket.setTcpNoDelay(true);
		this.in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
		this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
	}

	public RemoteDevice getRemoteDevice() { return remoteDevice; }

	public int getTransmitMTU() throws IOException
	{
		if (closed || socket == null || socket.isClosed()) { throw new IOException("L2CAP connection is closed"); }
		return transmitMtu;
	}

	public int getReceiveMTU() throws IOException
	{
		if (closed || socket == null || socket.isClosed()) { throw new IOException("L2CAP connection is closed"); }
		return receiveMtu;
	}

	public void send(byte[] data) throws IOException
	{
		if (data == null) { throw new NullPointerException("Data buffer cannot be null"); }
		if (closed || socket == null || socket.isClosed()) { throw new IOException("L2CAP connection is closed"); }
		
		if (data.length > transmitMtu)
		{
			throw new IOException("Packet size (" + data.length + ") exceeds TransmitMTU (" + transmitMtu + ")");
		}

		synchronized (out)
		{
			out.writeInt(data.length);
			out.write(data, 0, data.length);
			out.flush();
		}
	}

	public int receive(byte[] inBuf) throws IOException, InterruptedIOException
	{
		if (inBuf == null) { throw new NullPointerException("Receive buffer cannot be null"); }
		if (closed || socket == null || socket.isClosed()) { throw new IOException("L2CAP connection is closed"); }

		synchronized (in)
		{
			int packetLen;
			try { packetLen = in.readInt(); }
			catch (EOFException eof) { throw new IOException("Remote peer closed L2CAP connection"); }

			if (packetLen < 0 || packetLen > receiveMtu) { throw new IOException("Invalid L2CAP packet length: " + packetLen); }

			int copyLen = Math.min(packetLen, inBuf.length);
			in.readFully(inBuf, 0, copyLen);

			// If caller passed a smaller buffer than the packet, discard remaining bytes
			int remaining = packetLen - copyLen;
			while (remaining > 0)
			{
				long skipped = in.skip(remaining);
				if (skipped <= 0)
				{
					if (in.read() < 0) { throw new EOFException("Unexpected EOF while draining oversized packet"); }
					skipped = 1;
				}
				remaining -= (int) skipped;
			}
			return copyLen;
		}
	}

	public boolean ready() throws IOException
	{
		if (closed || socket == null || socket.isClosed()) { throw new IOException("L2CAP connection is closed"); }
		
		// At minimum a 4-byte length header must be available
		return in.available() >= 4;
	}

	public synchronized void close()
	{
		if (closed) { return; }
		closed = true;
		
		try { if (in != null) in.close(); }
		catch (IOException e) { } // Ignore it
		
		try { if (out != null) out.close(); }
		catch (IOException e) { } // Ignore it
		
		try { if (socket != null) socket.close(); }
		catch (IOException e) { } // Ignore it
	}

	private static int parsePsm(String raw)
	{
		String s = raw.trim();
		if (s.startsWith("0x") || s.startsWith("0X")) { return Integer.parseInt(s.substring(2), 16); }

		return Integer.parseInt(s);
	}

	private static int getIntParam(String key, int defaultValue, Map<String, String> params)
	{
		String val = params.get(key.toLowerCase(Locale.ENGLISH));
		if (val == null || val.length() == 0) { return defaultValue; }
		
		return Integer.parseInt(val);
	}

	private static RemoteURL parseUrl(String url)
	{
		String remainder = url.substring("btl2cap://".length());
		Map<String, String> params = new HashMap<String, String>();

		String[] semiParts = remainder.split(";", -1);
		String authorityAndId = semiParts[0];
		for (int i = 1; i < semiParts.length; i++)
		{
			String p = semiParts[i].trim();
			if (p.length() == 0) { continue; }
			
			int eq = p.indexOf('=');
			if (eq > 0)
			{
				String k = p.substring(0, eq).trim().toLowerCase(Locale.ENGLISH);
				String v = p.substring(eq + 1).trim();
				params.put(k, v);
			}
		}

		int colon = authorityAndId.indexOf(':');
		if (colon <= 0 || colon == authorityAndId.length() - 1)
		{
			throw new IllegalArgumentException("Malformed btl2cap target: " + url);
		}

		String target = authorityAndId.substring(0, colon).trim();
		String idPart = authorityAndId.substring(colon + 1).trim();
		boolean isServer = "localhost".equalsIgnoreCase(target);

		return new RemoteURL(isServer, isServer ? "localhost" : target.toUpperCase(Locale.ENGLISH),
			idPart, params);
	}

	private static final class RemoteURL
	{
		final boolean isServer;
		final String target;
		final String idPart;
		final Map<String, String> params;

		RemoteURL(boolean isServer, String target, String idPart, Map<String, String> params)
		{
			this.isServer = isServer;
			this.target = target;
			this.idPart = idPart;
			this.params = params;
		}
	}

	private static final class NetplayRemoteDevice extends RemoteDevice
	{
		NetplayRemoteDevice(String address, String name) throws Exception
		{
			super(address);
			setFriendlyName(name);
		}
	}
}
