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

import javax.bluetooth.DataElement;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;
import javax.microedition.io.StreamConnection;
import javax.microedition.io.StreamConnectionNotifier;

import org.recompile.mobile.Mobile;

public class RFCOMMConnectionNotifierImpl implements StreamConnectionNotifier
{
	private static final String PREFIX = "btspp://localhost:";
	private static int usedChannels = 1; // bits 1-30 = RFCOMM channels 1-30 (bit 0 thus unused)

	private final NetworkTransport.ServiceListener service;
	private final int channel;
	private final ServiceRecord serviceRecord;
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

		UUID serviceUuid;
		try { serviceUuid = new UUID(uuidStr, uuidStr.length() <= 8); }
		catch (IllegalArgumentException e) { throw new IOException("Invalid UUID in btspp server URL: " + url, e); }
		String uuid = serviceUuid.toString();

		String serviceName = "";
		if (semi >= 0)
		{
			for (String param : remainder.substring(semi + 1).split(";"))
			{
				if (param.regionMatches(true, 0, "name=", 0, 5))
				{
					String val = param.substring(5).trim();
					if (!val.isEmpty()) { serviceName = val; }
				}
			}
		}

		LocalDevice local = LocalDevice.getLocalDevice();
		RemoteDevice hostAsRemote;
		try { hostAsRemote = new NetplayRemoteDevice(local.getBluetoothAddress(), local.getFriendlyName()); }
		catch (Exception e) { throw new IOException("Failed to create host RemoteDevice", e); }

		this.channel = allocateChannel();
		NetworkTransport.ServiceListener published;
		try
		{
			ServiceRecordImpl record = new ServiceRecordImpl(hostAsRemote, channel, serviceUuid, channel, false);
			if (serviceName.length() > 0)
			{
				record.setAttributeValue(0x0100, new DataElement(DataElement.STRING, serviceName));
			}
			this.serviceRecord = record;

			NetworkTransport transport = NetworkTransport.getInstance();
			if (transport == null) { throw new IOException("Bluetooth transport is not available"); }
			published = transport.publish(channel, uuid, serviceName, false);
		}
		catch (IOException e)
		{
			usedChannels &= ~(1 << channel);
			throw e;
		}
		this.service = published;

		Mobile.log(Mobile.LOG_INFO, RFCOMMConnectionNotifierImpl.class.getName() + ": " + "Notifier on channel " + channel + " UUID " + uuid + " (TCP port " + service.getTcpPort() + ")");
	}

	public ServiceRecord getServiceRecord() { return serviceRecord; }

	/** The channel this notifier published. */
	public int getChannel() { return channel; }

	public StreamConnection acceptAndOpen() throws IOException
	{
		if (closed) { throw new IOException("RFCOMM notifier is closed"); }

		NetworkTransport.Link link = service.accept();

		String peerAddr = link.peerAddress();
		String peerName = link.peerName();
		RemoteDevice remoteDev;
		try
		{
			remoteDev = new NetplayRemoteDevice(
				(peerAddr != null) ? peerAddr : "000000000000",
				(peerName != null) ? peerName : "Connecting_Peer");
		}
		catch (Exception e)
		{
			link.close();
			throw new IOException("Failed to create RemoteDevice", e);
		}
		return new RFCOMMConnectionImpl(link, remoteDev);
	}

	public synchronized void close()
	{
		if (closed) { return; }
		closed = true;
		try { service.close(); }
		finally { usedChannels &= ~(1 << channel); }
	}

	private static synchronized int allocateChannel() throws IOException
	{
		int ch = Integer.numberOfTrailingZeros(~usedChannels);
		if (ch > 30) { throw new IOException("No free RFCOMM channels available (1-30)"); }
		
		usedChannels |= 1 << ch;
		return ch;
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
