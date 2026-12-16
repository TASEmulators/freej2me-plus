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

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

import javax.bluetooth.RemoteDevice;
import javax.microedition.io.StreamConnection;

public class RFCOMMConnectionImpl implements StreamConnection
{
	private RemoteDevice remoteDevice;
	private Socket socket;
	private DataInputStream in;
	private DataOutputStream out;
	private volatile boolean closed = false;

	RFCOMMConnectionImpl(Socket socket) throws IOException
 	{
		this(socket, null);
	}
  
	RFCOMMConnectionImpl(Socket socket, RemoteDevice remoteDevice) throws IOException
	{
		this.remoteDevice = remoteDevice;
		this.socket = socket;
		this.socket.setTcpNoDelay(true);
		this.in = new DataInputStream(socket.getInputStream());
		this.out = new DataOutputStream(socket.getOutputStream());
	}

	public RFCOMMConnectionImpl(String url) throws IOException
	{
		// Parse btspp://<addr>:<channel> URL
		if (url == null || !url.startsWith("btspp://"))
		{
			throw new IOException("Invalid btspp URL: " + url);
		}

		String remainder = url.substring("btspp://".length());
		int semi = remainder.indexOf(';');
		String hostPort = semi >= 0 ? remainder.substring(0, semi) : remainder;

		int colon = hostPort.indexOf(':');
		if (colon <= 0) { throw new IOException("Invalid btspp URL (missing port): " + url); }

		String btAddr = hostPort.substring(0, colon).toUpperCase();
		if ("localhost".equalsIgnoreCase(btAddr))
		{
			throw new IOException("Cannot open client connection to localhost; use btspp://localhost for server mode");
		}

		NetworkTransport transport = NetworkTransport.getInstance();
		if (transport == null) { throw new IOException("Bluetooth LAN transport not available"); }

		int channel;
		try { channel = Integer.parseInt(hostPort.substring(colon + 1)); }
		catch (NumberFormatException e) { throw new IOException("Invalid channel in btspp URL: " + url); }

		if(channel < 1 || channel > 30) { throw new IOException("Invalid RFCOMM channel:" + channel); }

		// Wait a bit since the peer's services may not have been announced yet
		NetworkTransport.ServiceInfo[] services = transport.waitForServices(btAddr);
		NetworkTransport.ServiceInfo target = null;
		for (NetworkTransport.ServiceInfo svc : services)
		{
			if (!svc.isL2cap && svc.psm == channel) { target = svc; break; }
		}

		if (target == null)
		{
			throw new IOException("No RFCOMM service with channel " + channel + " on " + btAddr
				+ " (saw " + services.length + " services: " + java.util.Arrays.toString(services) + ")");
		}

		Socket sock = new Socket();
		sock.connect(new InetSocketAddress(target.tcpHost, target.tcpPort), 5000);
		try { this.remoteDevice = new NetplayRemoteDevice(btAddr, "Peer"); }
		catch (Exception e)
		{
			try { sock.close(); }
			catch (IOException ignored) { }
			throw new IOException("Failed to create RemoteDevice", e);
		}
		this.socket = sock;
		this.socket.setTcpNoDelay(true);
		this.in = new DataInputStream(sock.getInputStream());
		this.out = new DataOutputStream(sock.getOutputStream());
	}

	public RemoteDevice getRemoteDevice() { return remoteDevice; }

	public InputStream openInputStream() throws java.io.UnsupportedEncodingException, java.io.EOFException { return in; }
	public OutputStream openOutputStream() { return out; }
	public DataInputStream openDataInputStream() throws java.io.UnsupportedEncodingException, java.io.EOFException { return in; }
	public DataOutputStream openDataOutputStream() { return out; }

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

	private static final class NetplayRemoteDevice extends RemoteDevice
	{
		NetplayRemoteDevice(String address, String name) throws IOException
		{
			super(address);
			setFriendlyName(name);
		}
	}
}
