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

import org.recompile.mobile.Mobile;

public class DeviceClass
{
	private static final int SERVICE_CLASS = 0xFFE000;
	private static final int MAJOR_DEVICE  = 0x001F00;
	private static final int MINOR_DEVICE  = 0x0000FC;
	private static final int VALID_BITS    = 0xFFFFFF;

	private final int devRecord;

	public DeviceClass(int record)
	{
		if ((record & ~VALID_BITS) != 0) { throw new IllegalArgumentException("Invalid DeviceClass record: " + record); }
	 
		Mobile.log(Mobile.LOG_WARNING, DeviceClass.class.getPackage().getName() + "." + DeviceClass.class.getSimpleName() + ": " + "DeviceClass record:" + record);
		this.devRecord = record;
	}

	public int getMajorDeviceClass() { return devRecord & MAJOR_DEVICE; }

	public int getMinorDeviceClass() { return devRecord & MINOR_DEVICE; }

	public int getServiceClasses() { return devRecord & SERVICE_CLASS; }
}
