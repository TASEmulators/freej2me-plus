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

import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

import javax.bluetooth.DataElement;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;

public class ServiceRecordImpl implements ServiceRecord
{
	private static final UUID UUID_L2CAP = new UUID(0x0100L);
	private static final UUID UUID_RFCOMM = new UUID(0x0003L);

	private final RemoteDevice hostDevice;
	private final Map<Integer, DataElement> attributes = new HashMap<Integer, DataElement>();
	private int deviceServiceClasses;

	private static final UUID UUID_BROWSE_PUBLIC = new UUID(0x1002L);
	private static final int L2CAP_PSM_RFCOMM = 0x0003;

	public ServiceRecordImpl(RemoteDevice hostDevice, int recordHandle, UUID serviceUUID, int channelOrPsm,
		boolean isL2cap, String serviceName)
	{
		if (hostDevice == null || serviceUUID == null) { throw new NullPointerException("Host device and service UUID cannot be null"); }
		
		this.hostDevice = hostDevice;

		attributes.put(0x0000, new DataElement(DataElement.U_INT_4, recordHandle & 0xFFFFFFFFL));

		// A record from a real SDP server carries these, and a MIDlet can also
		// ask for any of them. So put the browse group in as well.
		DataElement browseGroup = new DataElement(DataElement.DATSEQ);
		browseGroup.addElement(new DataElement(DataElement.UUID, UUID_BROWSE_PUBLIC));
		attributes.put(0x0005, browseGroup);

		DataElement languageBase = new DataElement(DataElement.DATSEQ);
		languageBase.addElement(new DataElement(DataElement.U_INT_2, 0x656EL)); // 'en'
		languageBase.addElement(new DataElement(DataElement.U_INT_2, 0x006AL)); // UTF-8
		languageBase.addElement(new DataElement(DataElement.U_INT_2, 0x0100L)); // base
		attributes.put(0x0006, languageBase);

		if (serviceName != null && serviceName.length() > 0)
		{
			attributes.put(0x0100, new DataElement(DataElement.STRING, serviceName));
		}

		DataElement classIdList = new DataElement(DataElement.DATSEQ);
		classIdList.addElement(new DataElement(DataElement.UUID, serviceUUID));
		attributes.put(0x0001, classIdList);

		DataElement protoList = new DataElement(DataElement.DATSEQ);
		if (isL2cap)
		{
			DataElement l2capSeq = new DataElement(DataElement.DATSEQ);
			l2capSeq.addElement(new DataElement(DataElement.UUID, UUID_L2CAP));
			l2capSeq.addElement(new DataElement(DataElement.U_INT_2, channelOrPsm & 0xFFFF));
			protoList.addElement(l2capSeq);
		}
		else
		{
			DataElement l2capSeq = new DataElement(DataElement.DATSEQ);
			l2capSeq.addElement(new DataElement(DataElement.UUID, UUID_L2CAP));
			l2capSeq.addElement(new DataElement(DataElement.U_INT_2, L2CAP_PSM_RFCOMM));
			protoList.addElement(l2capSeq);

			DataElement rfcommSeq = new DataElement(DataElement.DATSEQ);
			rfcommSeq.addElement(new DataElement(DataElement.UUID, UUID_RFCOMM));
			rfcommSeq.addElement(new DataElement(DataElement.U_INT_1, channelOrPsm & 0xFF));
			protoList.addElement(rfcommSeq);
		}
		attributes.put(0x0004, protoList);
	}

	public ServiceRecordImpl(RemoteDevice hostDevice, int recordHandle, UUID serviceUUID, int channelOrPsm, boolean isL2cap)
	{
		this(hostDevice, recordHandle, serviceUUID, channelOrPsm, isL2cap, null);
	}

	public int[] getAttributeIDs()
	{
		int[] ids = new int[attributes.size()];
		int i = 0;
		for (Integer id : attributes.keySet()) { ids[i++] = id; }
		Arrays.sort(ids);
		return ids;
	}

	public DataElement getAttributeValue(int attrID)
	{
		if (attrID < 0 || attrID > 0xFFFF) { throw new IllegalArgumentException("Attribute ID out of range: " + attrID); }
		return attributes.get(attrID);
	}

	public boolean setAttributeValue(int attrID, DataElement attrValue)
	{
		if (attrID < 0 || attrID > 0xFFFF) { throw new IllegalArgumentException("Attribute ID out of range: " + attrID); }
		if (attrID <= 0x0004) { return false; }
		
		if (attrValue == null) { attributes.remove(attrID); }
		else { attributes.put(attrID, attrValue); }
		
		return true;
	}

	public RemoteDevice getHostDevice() { return hostDevice; }

	public boolean populateRecord(int[] attrIDs)
	{
		if (attrIDs == null) { throw new NullPointerException("attrIDs cannot be null"); }
		if (attrIDs.length == 0) { throw new IllegalArgumentException("attrIDs cannot be empty"); }
		for (int id : attrIDs)
		{
			if (id < 0 || id > 0xFFFF) { throw new IllegalArgumentException("Invalid attribute ID: " + id); }
		}
		
		return true;
	}

	public void setDeviceServiceClasses(int classes)
	{
		if ((classes & ~0xFFE000) != 0) { throw new IllegalArgumentException("Invalid service class bits: " + classes); }
		this.deviceServiceClasses = classes;
	}

	public int getDeviceServiceClasses() { return deviceServiceClasses; }

	public String getConnectionURL(int requiredSecurity, boolean mustBeMaster)
	{
		boolean auth = false;
		boolean encrypt = false;
		switch (requiredSecurity)
		{
			case NOAUTHENTICATE_NOENCRYPT:
				break;
			case AUTHENTICATE_NOENCRYPT:
				auth = true;
				break;
			case AUTHENTICATE_ENCRYPT:
				auth = true;
				encrypt = true;
				break;
			default:
				throw new IllegalArgumentException("Invalid security level: " + requiredSecurity);
		}

		ProtocolEndpoint endpoint = extractEndpoint();
		if (endpoint == null) { return null; }

		String addr = hostDevice.getBluetoothAddress();
		return endpoint.scheme + "://" + addr + ":" + endpoint.portOrChannel
			+ ";authenticate=" + auth + ";encrypt=" + encrypt + ";master=" + mustBeMaster;
	}

	@SuppressWarnings("unchecked")
	private ProtocolEndpoint extractEndpoint()
	{
		DataElement protoList = attributes.get(0x0004);
		if (protoList == null || protoList.getDataType() != DataElement.DATSEQ) { return null; }

		int rfcommChannel = -1;
		int l2capPsm = -1;

		Enumeration<DataElement> elements = (Enumeration<DataElement>) protoList.getValue();
		while (elements.hasMoreElements())
		{
			DataElement entry = elements.nextElement();
			if (entry.getDataType() != DataElement.DATSEQ || entry.getSize() == 0) { continue; }
			
			Enumeration<DataElement> parts = (Enumeration<DataElement>) entry.getValue();
			DataElement first = parts.nextElement();
			if (first.getDataType() == DataElement.UUID && UUID_RFCOMM.equals(first.getValue()) && parts.hasMoreElements())
			{
				DataElement ch = parts.nextElement();
				rfcommChannel = (int) ch.getLong();
			}
			else if (first.getDataType() == DataElement.UUID && UUID_L2CAP.equals(first.getValue()) && parts.hasMoreElements())
			{
				DataElement psm = parts.nextElement();
				if (l2capPsm < 0) { l2capPsm = (int) psm.getLong(); }
			}
		}

		if (rfcommChannel > 0) { return new ProtocolEndpoint("btspp", rfcommChannel); }
		if (l2capPsm > 0) { return new ProtocolEndpoint("btl2cap", l2capPsm); }
		
		return null;
	}

	private static final class ProtocolEndpoint
	{
		final String scheme;
		final int portOrChannel;

		ProtocolEndpoint(String scheme, int portOrChannel)
		{
			this.scheme = scheme;
			this.portOrChannel = portOrChannel;
		}
	}
}
