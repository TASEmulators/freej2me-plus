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

import javax.microedition.io.StreamConnection;
import javax.microedition.io.StreamConnectionNotifier;

import org.recompile.mobile.Mobile;

public class RFCOMMConnectionNotifierImpl implements StreamConnectionNotifier
{
	private static final String PREFIX = "btspp://localhost:";
	private static int usedChannels = 1; // bits 1-30 = RFCOMM channels 1-30 (bit 0 thus unused)

	private final ServerSocket serverSocket;
	private final int channel;
	private volatile boolean closed = false;

	public RFCOMMConnectionNotifierImpl(String url) throws IOException
	{
		if (url == null || !url.regionMatches(true, 0, PREFIX, 0, PREFIX.length()))
		{
			throw new IOException("Invalid btspp server URL: " + url);
		}

		String remainder = url.substring(PREFIX.length());
		int semi = remainder.indexOf(';');
		String uuidStr = semi >= 0 ? remainder.substring(0, semi) : remainder;
		if (!uuidStr.matches("[0-9a-fA-F]{1,32}"))
		{
			throw new IOException("Invalid UUID in btspp server URL: " + url);
		}

		String uuid;
		try { uuid = new javax.bluetooth.UUID(uuidStr, false).toString(); }
		catch (IllegalArgumentException e) { throw new IOException("Invalid UUID in btspp server URL: " + url, e); }

		this.channel = allocateChannel();
		ServerSocket sock = null;
		try
		{
			sock = new ServerSocket(0);
			NetworkTransport transport = NetworkTransport.getInstance();
			if (transport != null)
			{
				String name = "RFCOMM_Ch_" + channel;
				if (semi >= 0)
				{
					for (String param : remainder.substring(semi + 1).split(";"))
					{
						if (param.regionMatches(true, 0, "name=", 0, 5))
						{
							String val = param.substring(5).trim();
							if (!val.isEmpty()) { name = val; }
						}
					}
				}
				transport.registerService(channel, uuid, transport.getLocalIp(), sock.getLocalPort(), name);
			}
		}
		catch (IOException e)
		{
			if (sock != null)
			{ 
				try { sock.close(); }
				catch (IOException ignored) { }
			}
			usedChannels &= ~(1 << channel);
			throw e;
		}
		this.serverSocket = sock;

		Mobile.log(Mobile.LOG_INFO, L2CAPConnectionNotifierImpl.class.getPackage().getName() + "." + L2CAPConnectionNotifierImpl.class.getSimpleName() + ": " + "Notifier on channel " + channel + " UUID " + uuid + " (TCP port " + serverSocket.getLocalPort() + ")");
	}

	public StreamConnection acceptAndOpen() throws IOException
	{
		if (closed) { throw new IOException("RFCOMM notifier is closed"); }
		return new RFCOMMConnectionImpl(serverSocket.accept());
	}

	public synchronized void close()
	{
		if (closed) { return; }
		closed = true;
		try
		{
			NetworkTransport transport = NetworkTransport.getInstance();
			if (transport != null) { transport.unregisterService(channel); }
			serverSocket.close();
		}
		catch (IOException e) { }
		finally { usedChannels &= ~(1 << channel); }
	}

	private static synchronized int allocateChannel() throws IOException
	{
		int ch = Integer.numberOfTrailingZeros(~usedChannels);
		if (ch > 30) { throw new IOException("No free RFCOMM channels available (1-30)"); }
		
		usedChannels |= 1 << ch;
		return ch;
	}
}
