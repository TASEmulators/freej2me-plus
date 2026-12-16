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

import java.io.IOException;
import javax.microedition.io.Connection;

public class RemoteDevice
{
	private final String address;
	private String friendlyName;
	private boolean authenticated;
	private boolean encrypted;
	private boolean trusted;

	public RemoteDevice(String address) throws BluetoothStateException
	{
		if (address == null) { throw new NullPointerException("Bluetooth address cannot be null"); }
		String normalized = address.trim().toUpperCase();
		if (normalized.length() != 12 || !isHexString(normalized))
		{
			throw new IllegalArgumentException("Invalid Bluetooth address: " + address);
		}
		this.address = normalized;
	}

	private static boolean isHexString(String s)
	{
		for (int i = 0; i < s.length(); i++) { if (Character.digit(s.charAt(i), 16) < 0) { return false; } }
		return true;
	}

	public String getBluetoothAddress() { return address; }

	public String getFriendlyName(boolean alwaysAsk) throws IOException
	{
		if (!alwaysAsk && friendlyName != null) { return friendlyName; }
		if (friendlyName == null) { friendlyName = "Net_Peer_" + address.substring(address.length() - 4); }
		return friendlyName;
	}

	public void setFriendlyName(String name) { this.friendlyName = name; }

	public static RemoteDevice getRemoteDevice(Connection conn) throws IOException
	{
		if (conn == null) { throw new NullPointerException("Connection cannot be null"); }
		if (conn instanceof L2CAPConnection && conn instanceof javax.bluetooth.impls.L2CAPConnectionImpl)
		{
			return ((javax.bluetooth.impls.L2CAPConnectionImpl) conn).getRemoteDevice();
		}
		if (conn instanceof javax.bluetooth.impls.RFCOMMConnectionImpl)
		{
			return ((javax.bluetooth.impls.RFCOMMConnectionImpl) conn).getRemoteDevice();
		}
		throw new IllegalArgumentException("Connection is not a recognized Bluetooth connection");
	}

	public boolean authenticate() throws IOException { this.authenticated = true; return true; }
	public boolean isAuthenticated() { return authenticated; }
	public boolean authorize(Connection conn) throws IOException { if (conn == null) throw new NullPointerException("Connection cannot be null"); return true; }
	public boolean isAuthorized(Connection conn) throws IOException { if (conn == null) throw new NullPointerException("Connection cannot be null"); return true; }
	public boolean encrypt(Connection conn, boolean on) throws IOException { if (conn == null) throw new NullPointerException("Connection cannot be null"); this.encrypted = on; return true; }
	public boolean isEncrypted() { return encrypted; }
	public boolean isTrustedDevice() { return trusted; }
	public void setTrustedDevice(boolean trusted) { this.trusted = trusted; }

	@Override
	public boolean equals(Object obj) { if (this == obj) return true; if (!(obj instanceof RemoteDevice)) return false; return address.equals(((RemoteDevice) obj).address); }

	@Override
	public int hashCode() { return address.hashCode(); }
}
