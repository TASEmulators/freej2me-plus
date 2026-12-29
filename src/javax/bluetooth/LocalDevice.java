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
package javax.bluetooth;

import java.util.HashMap;
import java.util.Hashtable;
import javax.microedition.io.Connection;
import javax.bluetooth.impls.RFCOMMConnectionNotifierImpl;
import javax.bluetooth.impls.L2CAPConnectionNotifierImpl;
import javax.bluetooth.impls.NetworkTransport;

import org.recompile.mobile.Mobile;

public class LocalDevice
{
	private static LocalDevice instance;
	private static final Hashtable<String, String> PROPERTIES = new Hashtable<String, String>();

	static
	{
		PROPERTIES.put("bluetooth.api.version", "1.1");
		PROPERTIES.put("bluetooth.master.switch", "true");
		PROPERTIES.put("bluetooth.sd.attr.retrievable.max", "256");
		PROPERTIES.put("bluetooth.connected.devices.max", "7");
		PROPERTIES.put("bluetooth.l2cap.receiveMTU.max", "672");
		PROPERTIES.put("bluetooth.sd.trans.max", "7");
		PROPERTIES.put("bluetooth.connected.inquiry.scan", "true");
		PROPERTIES.put("bluetooth.connected.page.scan", "true");
		PROPERTIES.put("bluetooth.connected.inquiry", "true");
		PROPERTIES.put("bluetooth.connected.page", "true");
	}

	private final String bluetoothAddress;
	private final DeviceClass deviceClass;
	private final DiscoveryAgent discoveryAgent;
	public String friendlyName;
	private int discoverableMode = DiscoveryAgent.NOT_DISCOVERABLE;

	private LocalDevice() throws BluetoothStateException
	{
		this.bluetoothAddress = generateVirtualAddress();
		this.deviceClass = new DeviceClass(0x200 | 0x04);
		this.friendlyName = Mobile.netplayDeviceName;

		// Initialize LAN transport (starts embedded registry, begins discovery)
		NetworkTransport.init(bluetoothAddress, friendlyName);

		this.discoveryAgent = new DiscoveryAgent(this);
		instance = this;
	}

	private static String generateVirtualAddress()
	{
		HashMap<String, String> settings = (Mobile.config == null) ? null : Mobile.config.sysSettings;
		if (settings != null)
		{
			String pubkey = netplay.wan.DeviceIdentity.makeIdentity(settings,
				new Runnable() { public void run() { Mobile.config.saveSystemConfig(); } }).getPubkey();
			String addr = NetworkTransport.wanAddress(pubkey);
			if (addr != null && addr.length() == 12) { return addr; }
		}
	
		long randPart = System.nanoTime() & 0xFFFFFFFFFFL;
		return String.format("02%010X", randPart);
	}

	public static synchronized LocalDevice getLocalDevice() throws BluetoothStateException
	{
		if (instance == null) { instance = new LocalDevice(); }
		return instance;
	}

	public static boolean isPowerOn() { return instance != null; }

	public static String getProperty(String property)
	{
		if (property == null) { return null; }
		return PROPERTIES.get(property);
	}

	public String getBluetoothAddress() { return bluetoothAddress; }
	public String getFriendlyName() { return friendlyName; }
	public DeviceClass getDeviceClass() { return deviceClass; }
	public DiscoveryAgent getDiscoveryAgent() { return discoveryAgent; }
	public int getDiscoverable() { return discoverableMode; }

	public boolean setDiscoverable(int mode) throws BluetoothStateException
	{
		if (mode != DiscoveryAgent.GIAC && mode != DiscoveryAgent.LIAC
			&& mode != DiscoveryAgent.NOT_DISCOVERABLE
			&& (mode < DiscoveryAgent.LIAC || mode > 0xFFFFFF))
		{
			throw new IllegalArgumentException("Invalid discoverable mode: " + mode);
		}
		this.discoverableMode = mode;
		return true;
	}

	public ServiceRecord getRecord(Connection notifier)
	{
		if (notifier == null) { throw new NullPointerException("Notifier cannot be null"); }
		if (notifier instanceof L2CAPConnectionNotifierImpl)
		{
			return ((L2CAPConnectionNotifierImpl) notifier).getServiceRecord();
		}
		else if (notifier instanceof RFCOMMConnectionNotifierImpl)
		{
			return ((RFCOMMConnectionNotifierImpl) notifier).getServiceRecord();
		}
		throw new IllegalArgumentException("Notifier is not a registered Bluetooth notifier");
	}

	public void updateRecord(ServiceRecord srvRecord) throws ServiceRegistrationException
	{
		if (srvRecord == null) { throw new NullPointerException("ServiceRecord cannot be null"); }
	}

	public void setDeviceFriendlyName(String name) { this.friendlyName = name; }
}
