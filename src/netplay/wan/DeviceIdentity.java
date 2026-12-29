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
package netplay.wan;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;

// Holds this instance's identity on the netplay online server. Its ID is
// comprised of 16 random bytes, stored as 32 hex chars in the system config
// while its public key is the first 16 bytes of a SHA-256 of the ID.
public final class DeviceIdentity
{
	private final String pubkey;
	private final String name;

	private DeviceIdentity(String pubkey, String name)
	{
		this.pubkey = pubkey;
		this.name = name;
	}

	public String getPubkey() { return pubkey; }

	public String getName() { return name; }

	public static DeviceIdentity makeIdentity(HashMap<String, String> settings, Runnable save)
	{
		String name = settings.get("bluetoothDeviceName");
		if (name == null || name.trim().length() == 0) { name = "FreeJ2ME-Plus"; }

		String secret = settings.get("netplayIdentity");
		if (secret == null || secret.trim().length() != 32)
		{
			byte[] raw = new byte[16];
			new SecureRandom().nextBytes(raw);
			secret = hex(raw);
			settings.put("netplayIdentity", secret);
			if (save != null) { save.run(); }
		}

		return new DeviceIdentity(derive(secret), name);
	}

	private static String derive(String secret)
	{
		try
		{
			MessageDigest sha = MessageDigest.getInstance("SHA-256");
			byte[] digest = sha.digest(secret.toLowerCase(Locale.ENGLISH).getBytes("UTF-8"));
			byte[] half = new byte[16];
			System.arraycopy(digest, 0, half, 0, half.length);
			return hex(half);
		}
		catch (Exception e)
		{
			// This REALLY shouldn't happen in a proper JVM, but in any case,
			// default to the secret string itself, not like we have a choice.
			return secret.toLowerCase(Locale.ENGLISH);
		}
	}

	private static String hex(byte[] bytes)
	{
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes) { sb.append(String.format("%02x", Integer.valueOf(b & 0xFF))); }
		return sb.toString();
	}
}
