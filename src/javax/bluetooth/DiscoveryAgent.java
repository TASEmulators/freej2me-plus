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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class DiscoveryAgent
{
	public static final int CACHED = 0x00;
	public static final int GIAC = 0x9E8B33;
	public static final int LIAC = 0x9E8B00;
	public static final int NOT_DISCOVERABLE = 0x00;
	public static final int PREKNOWN = 0x01;

	private final LocalDevice localDevice;
	private final ArrayList<RemoteDevice> cachedDevices = new ArrayList<RemoteDevice>();
	private final AtomicInteger nextTransId = new AtomicInteger(1);
	private final ConcurrentHashMap<Integer, Boolean> cancelledSearches = new ConcurrentHashMap<Integer, Boolean>();

	private volatile DiscoveryListener activeInquiryListener;
	private volatile boolean inquiryCancelled;

	DiscoveryAgent(LocalDevice localDevice) { this.localDevice = localDevice; }

	public RemoteDevice[] retrieveDevices(int option)
	{
		if (option == CACHED)
		{
			synchronized (cachedDevices)
			{
				return cachedDevices.isEmpty() ? new RemoteDevice[0] : cachedDevices.toArray(new RemoteDevice[0]);
			}
		}
		if (option == PREKNOWN) { return new RemoteDevice[0]; }
		throw new IllegalArgumentException("Invalid retrieveDevices option: " + option);
	}

	public boolean startInquiry(int accessCode, final DiscoveryListener listener) throws BluetoothStateException
	{
		if (listener == null) { throw new NullPointerException("DiscoveryListener cannot be null"); }
		if (accessCode != GIAC && accessCode != LIAC && (accessCode < 0x9E8B00 || accessCode > 0x9E8B3F))
		{
			throw new IllegalArgumentException("Invalid access code: " + accessCode);
		}
		if (activeInquiryListener != null) { throw new BluetoothStateException("An inquiry is already in progress"); }

		activeInquiryListener = listener;
		inquiryCancelled = false;

		Thread inquiryThread = new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				try
				{
					
				}
				catch (Exception e)
				{
					System.err.println("[JSR82] Inquiry error: " + e.getMessage());
					listener.inquiryCompleted(DiscoveryListener.INQUIRY_ERROR);
				}
				finally
				{
					activeInquiryListener = null;
				}
			}
		}, "JSR82-Inquiry");
		inquiryThread.setDaemon(true);
		inquiryThread.start();
		return true;
	}

	public boolean cancelInquiry(DiscoveryListener listener)
	{
		if (listener == null) { throw new NullPointerException("DiscoveryListener cannot be null"); }
		if (activeInquiryListener == listener) { inquiryCancelled = true; return true; }
		return false;
	}

	public int searchServices(int[] attrSet, final UUID[] uuidSet, final RemoteDevice btDev, final DiscoveryListener discListener)
		throws BluetoothStateException
	{
		if (uuidSet == null || btDev == null || discListener == null) { throw new NullPointerException("uuidSet, btDev, and discListener cannot be null"); }
		if (uuidSet.length == 0) { throw new IllegalArgumentException("uuidSet cannot be empty"); }

		final int transId = nextTransId.getAndIncrement();
		cancelledSearches.put(transId, Boolean.FALSE);

		Thread searchThread = new Thread(new Runnable()
		{
			@Override
			public void run()
			{
				int status = DiscoveryListener.SERVICE_SEARCH_ERROR;
				try
				{
					
				}
				catch (Exception e)
				{
					System.err.println("[JSR82] Service search error: " + e.getMessage());
					status = DiscoveryListener.SERVICE_SEARCH_DEVICE_NOT_REACHABLE;
				}
				finally
				{
					cancelledSearches.remove(transId);
					discListener.serviceSearchCompleted(transId, status);
				}
			}
		}, "JSR82-SvcSearch-" + transId);
		searchThread.setDaemon(true);
		searchThread.start();
		return transId;
	}

	public boolean cancelServiceSearch(int transID)
	{
		if (cancelledSearches.containsKey(transID)) { cancelledSearches.put(transID, Boolean.TRUE); return true; }
		return false;
	}

	public String selectService(UUID uuid, int security, boolean master) throws BluetoothStateException
	{
		if (uuid == null) { throw new NullPointerException("UUID cannot be null"); }

		try
		{
			RemoteDevice[] cached;
			synchronized (cachedDevices) { cached = cachedDevices.toArray(new RemoteDevice[0]); }
			for (RemoteDevice dev : cached)
			{
				
			}
		}
		catch (Exception e) { System.err.println("[JSR82] selectService error: " + e.getMessage()); }
		return null;
	}
}
