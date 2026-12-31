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

import java.io.InputStream;
import java.io.OutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import javax.bluetooth.impls.L2CAPConnectionImpl;
import javax.bluetooth.impls.L2CAPConnectionNotifierImpl;
import javax.microedition.io.file.FileConnectionImpl;
import javax.wireless.messaging.MessageConnectionImpl;

import org.recompile.mobile.Mobile;

public class Connector
{

	public static final int READ = 1;
	public static final int READ_WRITE = 3;
	public static final int WRITE = 2;

	private static OutputStream output = null;

	private static boolean isHttpUrl(String name)
	{
		return name.startsWith("http://") || name.startsWith("https://") || name.startsWith("dojanetstub://");
	}

	public static InputStream openInputStream(String name) throws IOException
	{
		if (name.startsWith("scratchpad:"))
		{
			return new com.nttdocomo.util.ScratchPadConnection(name).openInputStream();
		}
		if (name.startsWith("file://"))
		{
			InputConnection conn = (InputConnection) open(name, READ, false);
			return conn.openInputStream();
		}
		if (isHttpUrl(name))
		{
			return ((HttpConnection) open(name, READ, false)).openInputStream();
		}
		return new InputConnectionImpl(name).openInputStream();
	}

	public static DataInputStream openDataInputStream(String name) throws IOException
	{
		if (name.startsWith("scratchpad:"))
		{
			return new com.nttdocomo.util.ScratchPadConnection(name).openDataInputStream();
		}
		if (name.startsWith("file://"))
		{
			InputConnection conn = (InputConnection) open(name, READ, false);
			return conn.openDataInputStream();
		}
		if (isHttpUrl(name))
		{
			return ((HttpConnection) open(name, READ, false)).openDataInputStream();
		}
		return new InputConnectionImpl(name).openDataInputStream();
	}

	public static Connection open(String name) throws IOException { return open(name, 3, false); }

	public static Connection open(String name, int mode) throws IOException { return open(name, mode, false); }

	public static Connection open(String name, int mode, boolean timeouts) throws IOException
	{
		if (name.startsWith("scratchpad:"))
		{
			return new com.nttdocomo.util.ScratchPadConnection(name);
		}

		if (name.startsWith("resource:")) // older Siemens phones?
		{
			return new InputConnectionImpl(name);
		}

		// Network connections are only permitted when networking is enabled in
		// FreeJ2ME-Plus. Here we always return an HttpConnection, but it never
		// really does any I/O work when the networking flag is disabled.
		if (isHttpUrl(name)) { return new HttpConnectionImpl(name); }

		// Socket connections, also gated by the networking flag.
		if (name.startsWith("socket://") || name.startsWith("serversocket://") || name.startsWith("ssl://"))
		{
			if (!Mobile.enableNetworking)
			{
				throw new ConnectionNotFoundException("Networking is disabled: " + name);
			}
			if (name.startsWith("ssl://"))
			{
				return new SecureConnectionImpl(name, timeouts);
			}
			
			// MIDP uses "socket://:port" to open a ServerSocketConnection.
			String spec = name.startsWith("socket://") ? name.substring("socket://".length())
				: name.substring("serversocket://".length());
			if (name.startsWith("serversocket://") || spec.length() == 0 || spec.startsWith(":"))
			{
				return new ServerSocketConnectionImpl(name);
			}
			return new SocketConnectionImpl(name, timeouts);
		}

		// JSR-75 File Connection API
		if (name.startsWith("file://")) { return new FileConnectionImpl(name, mode); }

		// JSR-82 Bluetooth API
		if (name.startsWith("btl2cap://localhost"))
		{
			return L2CAPConnectionNotifierImpl.openNotifier(name, mode);
		}
		if (name.startsWith("btl2cap://"))
		{
			return new L2CAPConnectionImpl(name, mode);
		}
		if (name.startsWith("btspp://localhost"))
		{
			return new javax.bluetooth.impls.RFCOMMConnectionNotifierImpl(name);
		}
		if (name.startsWith("btspp://"))
		{
			return new javax.bluetooth.impls.RFCOMMConnectionImpl(name);
		}

		if(Mobile.usingMessagingAPI) { return new MessageConnectionImpl(name); }

		throw new ConnectionNotFoundException("Unsupported protocol: " + name);
	}

	public static DataOutputStream openDataOutputStream(String name) throws IOException
	{
		if (name.startsWith("scratchpad:"))
		{
			return new com.nttdocomo.util.ScratchPadConnection(name).openDataOutputStream();
		}
		if (name.startsWith("file://"))
		{
			OutputConnection conn = (OutputConnection) open(name, WRITE, false);
			return conn.openDataOutputStream();
		}
		if (isHttpUrl(name))
		{
			return ((HttpConnection) open(name, WRITE, false)).openDataOutputStream();
		}
		return new DataOutputStream(output);
	}

	public static OutputStream openOutputStream(String name) throws IOException
	{
		if (name.startsWith("scratchpad:"))
		{
			return new com.nttdocomo.util.ScratchPadConnection(name).openOutputStream();
		}
		if (name.startsWith("file://"))
		{
			OutputConnection conn = (OutputConnection) open(name, WRITE, false);
			return conn.openOutputStream();
		}
		if (isHttpUrl(name))
		{
			return ((HttpConnection) open(name, WRITE, false)).openOutputStream();
		}
		return output;
	}

}
