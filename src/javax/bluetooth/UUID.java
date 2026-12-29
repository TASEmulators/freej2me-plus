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

public class UUID
{
	private static final long[] baseUUID = {0x00001000L, 0x80000080L, 0x5F9B34FBL };
	private long[] UUIDval  = { 0x00000000L, 0x00000000L, 0x00000000L, 0x00000000L };

	public UUID(long uuidValue) throws IllegalArgumentException
	{
		if (uuidValue < 0L || uuidValue > 0xffffffffL) { throw new IllegalArgumentException("Invalid UUID Value, must be between 0 an (2^32)-1"); }
		else
		{
			UUIDval[0] = uuidValue;
			UUIDval[1] = baseUUID[0];
			UUIDval[2] = baseUUID[1];
			UUIDval[3] = baseUUID[2];
		}
	}

	public UUID(String uuidValue, boolean shortUUID) throws IllegalArgumentException, NullPointerException, NumberFormatException
	{
		int length = uuidValue.length();

		if(length == 0 || length > 32 || (shortUUID && length > 8) )
		{
			throw new IllegalArgumentException("Received an UUID with invalid length.");
		}

		if (shortUUID)
		{
			String formattedUuidValue = String.format("%1$" + 8 + "s", uuidValue).replace(' ', '0');
			UUIDval[0] = Long.parseLong(formattedUuidValue, 16);
			UUIDval[1] = baseUUID[0];
			UUIDval[2] = baseUUID[1];
			UUIDval[3] = baseUUID[2];
		}
		else
		{
			String formattedUuidValue = String.format("%1$" + 32 + "s", uuidValue).replace(' ', '0');
			UUIDval[0] = Long.parseLong(formattedUuidValue.substring(0, 8), 16);
			UUIDval[1] = Long.parseLong(formattedUuidValue.substring(8, 16), 16);
			UUIDval[2] = Long.parseLong(formattedUuidValue.substring(16, 24), 16);
			UUIDval[3] = Long.parseLong(formattedUuidValue.substring(24, 32), 16);
		}
	}

	@Override
	public boolean equals(Object value)
	{
		if (this == value) { return true; }
		if (!(value instanceof UUID)) { return false; }
		
		UUID uuid = (UUID) value;
		return UUIDval[0] == uuid.UUIDval[0]
			&& UUIDval[1] == uuid.UUIDval[1]
			&& UUIDval[2] == uuid.UUIDval[2]
			&& UUIDval[3] == uuid.UUIDval[3];
	}

	@Override
	public int hashCode()
	{
		long h = 17L;
		for (int i = 0; i < 4; i++) { h = 31L * h + UUIDval[i]; }
		
		return (int) (h ^ (h >>> 32));
	}

	// Prints the full, padded UUID string. We need this for Netplay
	public String toFullString()
	{
		return String.format("%08X%08X%08X%08X", UUIDval[0], UUIDval[1], UUIDval[2], UUIDval[3]);
	}

	@Override
	public String toString()
	{
		String uuidString = String.format("%08X%08X%08X%08X", UUIDval[0], UUIDval[1], UUIDval[2], UUIDval[3]);
		uuidString = uuidString.replaceFirst("^0+", "");
		return uuidString.length() == 0 ? "0" : uuidString;
	}
}
