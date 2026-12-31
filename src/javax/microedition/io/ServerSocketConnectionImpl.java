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
import java.net.ServerSocket;
import java.net.Socket;

import org.recompile.mobile.Mobile;

public class ServerSocketConnectionImpl implements ServerSocketConnection
{
	private final ServerSocket serverSocket;

	public ServerSocketConnectionImpl(String name) throws IOException
	{
		String spec = name;
		if (spec.startsWith("socket://")) { spec = spec.substring("socket://".length()); }
		else if (spec.startsWith("serversocket://")) { spec = spec.substring("serversocket://".length()); }

		int port = 0;
		int colon = spec.indexOf(':');
		if (colon >= 0)
		{
			try { port = Integer.parseInt(spec.substring(colon + 1)); }
			catch (NumberFormatException e) { throw new IOException("Invalid server socket port in: " + name); }
		}
		else if (spec.length() > 0)
		{
			try { port = Integer.parseInt(spec); }
			catch (NumberFormatException e) { throw new IOException("Invalid server socket port in: " + name); }
		}
		if (port < 0 || port > 65535) { throw new IOException("Invalid server socket port in: " + name); }

		serverSocket = new ServerSocket(port, 50);
		Mobile.log(Mobile.LOG_INFO, ServerSocketConnectionImpl.class.getName()
			+ ": Listening on port " + serverSocket.getLocalPort());
	}

	public StreamConnection acceptAndOpen() throws IOException
	{
		Socket accepted = serverSocket.accept();
		return new SocketConnectionImpl(accepted);
	}

	public String getLocalAddress()
	{
		try
		{
			InetAddress local = serverSocket.getInetAddress();
			if (local != null) { return local.getHostAddress(); }
			return InetAddress.getLocalHost().getHostAddress();
		}
		catch (IOException e) { return "127.0.0.1"; }
	}

	public int getLocalPort() { return serverSocket.getLocalPort(); }

	public void close()
	{
		try { serverSocket.close(); }
		catch (IOException e)
		{
			Mobile.log(Mobile.LOG_WARNING, ServerSocketConnectionImpl.class.getName()
				+ ": Failed to close server socket: " + e.getMessage());
		}
	}

	public InputStream openInputStream() throws UnsupportedEncodingException, EOFException
	{
		throw new UnsupportedEncodingException("ServerSocketConnection cannot open an input stream");
	}

	public DataInputStream openDataInputStream() throws UnsupportedEncodingException, EOFException
	{
		return new DataInputStream(openInputStream());
	}

	public OutputStream openOutputStream()
	{
		throw new RuntimeException("ServerSocketConnection cannot open an output stream");
	}

	public DataOutputStream openDataOutputStream()
	{
		return new DataOutputStream(openOutputStream());
	}
}
