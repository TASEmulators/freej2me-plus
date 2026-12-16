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
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.HashMap;
import java.util.Map;
import javax.bluetooth.DataElement;
import javax.bluetooth.L2CAPConnection;
import javax.bluetooth.L2CAPConnectionNotifier;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;

import org.recompile.mobile.Mobile;

public class L2CAPConnectionNotifierImpl implements L2CAPConnectionNotifier
{
	private static int nextPsm = 0x1001;
	
	private final ServerSocket serverSocket;
	private final int psm;
	private final ServiceRecord serviceRecord;
	private final String clientUrlTemplate;
	private final int mode;
	private volatile boolean closed = false;

	public L2CAPConnectionNotifierImpl(String serverUrl, int mode,
		UUID serviceUuid, String serviceName, int psm, int receiveMtu,
		int transmitMtu, int recordHandle) throws IOException
	{
		if (serviceUuid == null) { throw new NullPointerException("serviceUuid cannot be null"); }
		
		this.mode = mode;
		this.psm = psm;
		this.serverSocket = new ServerSocket(0);
		int boundTcpPort = this.serverSocket.getLocalPort();

		LocalDevice local = LocalDevice.getLocalDevice();
		String localAddr = local.getBluetoothAddress();

		RemoteDevice hostAsRemote;
		try { hostAsRemote = new NetplayRemoteDevice(localAddr, local.getFriendlyName()); }
		catch (Exception e) { throw new IOException("Failed to create host RemoteDevice", e); }
		ServiceRecordImpl record = new ServiceRecordImpl(hostAsRemote, recordHandle, serviceUuid, psm, true);
		if (serviceName != null && serviceName.length() > 0)
		{
			record.setAttributeValue(0x0100, new DataElement(DataElement.STRING, serviceName));
		}
		this.serviceRecord = record;

		this.clientUrlTemplate = "btl2cap://" + localAddr + ":" + psm
			+ ";ReceiveMTU=" + receiveMtu + ";TransmitMTU=" + transmitMtu;

		// Publish the service (including our TCP endpoint) so it
		// travels with the announcements to every available peer
		NetworkTransport transport = NetworkTransport.getInstance();
		if (transport != null)
		{
			transport.registerService(psm, serviceUuid.toString(), transport.getLocalIp(), boundTcpPort, serviceName, true);
		}

		Mobile.log(Mobile.LOG_INFO, L2CAPConnectionNotifierImpl.class.getName() + ": " + "Notifier listening on PSM " + psm + " (TCP port " + boundTcpPort + ")");
	}

	public static synchronized L2CAPConnectionNotifierImpl openNotifier(String url, int mode) throws IOException
	{
		if (url == null || !url.startsWith("btl2cap://localhost:"))
			{ throw new IllegalArgumentException("Invalid btl2cap server URL: " + url); }

		String remainder = url.substring("btl2cap://localhost:".length());
		Map<String, String> params = new HashMap<String, String>();

		String[] semiParts = remainder.split(";", -1);
		String rawUuid = semiParts[0].trim();
		if (rawUuid.length() == 0) { throw new IllegalArgumentException("Missing UUID in btl2cap URL: " + url); }

		for (int i = 1; i < semiParts.length; i++)
		{
			String part = semiParts[i].trim();
			if (part.length() == 0) { continue; }
			int eq = part.indexOf('=');
			if (eq > 0)
			{
				String key = part.substring(0, eq).trim().toLowerCase();
				String val = part.substring(eq + 1).trim();
				params.put(key, val);
			}
		}

		UUID serviceUuid = new UUID(rawUuid, rawUuid.length() <= 8);
		String serviceName = params.containsKey("name") ? params.get("name") : "";
		int receiveMtu = parseMtu(params.get("receivemtu"), L2CAPConnection.DEFAULT_MTU);
		int transmitMtu = parseMtu(params.get("transmitmtu"), L2CAPConnection.DEFAULT_MTU);

		int psm = nextPsm;
		nextPsm += 2;
		if (nextPsm > 0xFFFF) { nextPsm = 0x1001; }

		return new L2CAPConnectionNotifierImpl(url, mode, serviceUuid,
			serviceName, psm, receiveMtu, transmitMtu, psm);
	}

	private static int parseMtu(String raw, int fallback)
	{
		if (raw == null || raw.length() == 0) { return fallback; }
		
		int parsed = Integer.parseInt(raw);
		return Math.max(L2CAPConnection.MINIMUM_MTU, parsed);
	}

	public ServiceRecord getServiceRecord() { return serviceRecord; }

	public L2CAPConnection acceptAndOpen() throws IOException
	{
		if (closed) { throw new IOException("L2CAP notifier is closed"); }
		try
		{
			Socket clientSocket = serverSocket.accept();
			clientSocket.setTcpNoDelay(true);
			RemoteDevice remoteDev;
			try { remoteDev = new NetplayRemoteDevice("000000000000", "Connecting_Peer"); }
			catch (Exception e) { throw new IOException("Failed to create RemoteDevice", e); }
			return new L2CAPConnectionImpl(clientUrlTemplate, mode, clientSocket, remoteDev);
		}
		catch (SocketException se)
		{
			if (closed) { throw new IOException("L2CAP notifier closed while accepting connection"); }
			throw se;
		}
	}

	public synchronized void close()
	{
		if (closed) { return; }
		closed = true;
		try
		{
			NetworkTransport transport = NetworkTransport.getInstance();
			if (transport != null) { transport.unregisterService(psm, true); }
			serverSocket.close();
		}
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
