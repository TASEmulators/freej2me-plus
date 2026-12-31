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
package javax.microedition.io;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;

import javax.net.SocketFactory;
import javax.net.ssl.SSLSocketFactory;

import org.recompile.mobile.Mobile;

public class SocketConnectionImpl implements SocketConnection
{
	protected static final int TIMEOUT_MS = 15000;

	protected final Socket socket;

	public SocketConnectionImpl(String name, boolean timeouts) throws IOException
	{
		String spec = name;
		boolean ssl = false;
		if (spec.startsWith("ssl://"))
		{
			spec = spec.substring("ssl://".length());
			ssl = true;
		}
		else if (spec.startsWith("socket://")) { spec = spec.substring("socket://".length()); }

		String host;
		int port;
		int colon = spec.lastIndexOf(':');
		if (colon >= 0)
		{
			host = spec.substring(0, colon);
			if (host.startsWith("[") && host.endsWith("]")) { host = host.substring(1, host.length() - 1); }
			
			try { port = Integer.parseInt(spec.substring(colon + 1)); }
			catch (NumberFormatException e) { throw new IOException("Invalid socket port in: " + name); }
		}
		else
		{
			host = spec;
			port = ssl ? 443 : 80;
		}
		if (host.length() == 0) { host = "localhost"; }
		if (port < 1 || port > 65535) { throw new IOException("Invalid socket port in: " + name); }

		SocketFactory factory = ssl ? SSLSocketFactory.getDefault() : SocketFactory.getDefault();
		Socket newlyCreated = factory.createSocket();
		try
		{
			newlyCreated.connect(new java.net.InetSocketAddress(host, port),
				timeouts ? TIMEOUT_MS : 0);
			newlyCreated.setSoTimeout(timeouts ? TIMEOUT_MS : 0);
		}
		catch (IOException e)
		{
			try { newlyCreated.close(); }
			catch (IOException ignored) {}
			throw e;
		}
		socket = newlyCreated;
		Mobile.log(Mobile.LOG_INFO, SocketConnectionImpl.class.getName() + ": Connected to " + host + ":" + port);
	}

	public SocketConnectionImpl(Socket accepted) { socket = accepted; }

	private static UnsupportedEncodingException wrap(IOException e)
	{
		UnsupportedEncodingException uee = new UnsupportedEncodingException(e.getMessage());
		uee.initCause(e);
		return uee;
	}

	public InputStream openInputStream() throws UnsupportedEncodingException, EOFException
	{
		try { return socket.getInputStream(); }
		catch (IOException e) { throw wrap(e); }
	}

	public DataInputStream openDataInputStream() throws UnsupportedEncodingException, EOFException
	{
		return new DataInputStream(openInputStream());
	}

	public OutputStream openOutputStream()
	{
		try { return socket.getOutputStream(); }
		catch (IOException e) { throw new RuntimeException(e.getMessage(), e); }
	}

	public DataOutputStream openDataOutputStream()
	{
		return new DataOutputStream(openOutputStream());
	}

	public String getAddress()
	{
		InetAddress addr = socket.getInetAddress();
		return addr == null ? "" : addr.getHostAddress();
	}

	public String getLocalAddress()
	{
		InetAddress addr = socket.getLocalAddress();
		return addr == null ? "" : addr.getHostAddress();
	}

	public int getLocalPort() { return socket.getLocalPort(); }

	public int getPort() { return socket.getPort(); }

	public int getSocketOption(byte option)
	{
		try
		{
			switch (option)
			{
				case DELAY: return socket.getTcpNoDelay() ? 0 : 1;
				case KEEPALIVE: return socket.getKeepAlive() ? 1 : 0;
				case LINGER: return socket.getSoLinger();
				case RCVBUF: return socket.getReceiveBufferSize();
				case SNDBUF: return socket.getSendBufferSize();
				default: throw new IllegalArgumentException("Invalid socket option: " + option);
			}
		}
		catch (SocketException e) { throw new RuntimeException(e.getMessage(), e); }
	}

	public void setSocketOption(byte option, int value)
	{
		try
		{
			switch (option)
			{
				case DELAY: socket.setTcpNoDelay(value == 0); break;
				case KEEPALIVE: socket.setKeepAlive(value != 0); break;
				case LINGER:
					if (value < 0) { socket.setSoLinger(false, 0); }
					else { socket.setSoLinger(true, value); }
					break;
				case RCVBUF: socket.setReceiveBufferSize(value); break;
				case SNDBUF: socket.setSendBufferSize(value); break;
				default: throw new IllegalArgumentException("Invalid socket option: " + option);
			}
		}
		catch (SocketException e) { throw new RuntimeException(e.getMessage(), e); }
	}

	public void close()
	{
		try { socket.close(); }
		catch (IOException e)
		{
			Mobile.log(Mobile.LOG_WARNING, SocketConnectionImpl.class.getName()
				+ ": Failed to close socket: " + e.getMessage());
		}
	}
}
