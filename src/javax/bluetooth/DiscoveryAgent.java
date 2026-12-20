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

import javax.bluetooth.impls.NetworkTransport;

import org.recompile.mobile.Mobile;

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
				// Run an inquiry immediately in case the app is asking for a
				// list of devices and there is no cache built yet.
				if (cachedDevices.isEmpty())
				{
					NetworkTransport transport = NetworkTransport.getInstance();
					if (transport != null)
					{
						RemoteDevice[] known = transport.getRemoteDevices();
						for (int i = 0; i < known.length; i++) { cachedDevices.add(known[i]); }
					}
				}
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
					NetworkTransport transport = NetworkTransport.getInstance();
					if (transport == null)
					{
						listener.inquiryCompleted(DiscoveryListener.INQUIRY_ERROR);
						return;
					}

					// Wrap listener to cache discovered devices
					DiscoveryListener wrapper = new DiscoveryListener()
					{
						@Override
						public void deviceDiscovered(RemoteDevice btDevice, DeviceClass cod)
						{
							synchronized (cachedDevices)
							{
								if (!cachedDevices.contains(btDevice)) { cachedDevices.add(btDevice); }
							}
							listener.deviceDiscovered(btDevice, cod);
						}
						@Override public void inquiryCompleted(int discType) { listener.inquiryCompleted(discType); }
						@Override public void servicesDiscovered(int transID, ServiceRecord[] servRecord) { listener.servicesDiscovered(transID, servRecord); }
						@Override public void serviceSearchCompleted(int transID, int respCode) { listener.serviceSearchCompleted(transID, respCode); }
					};

					transport.inquire(wrapper, false);
				}
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, DiscoveryAgent.class.getName() + ": " + "Inquiry error: " + e.getMessage());
					listener.inquiryCompleted(DiscoveryListener.INQUIRY_ERROR);
				}
				finally
				{
					activeInquiryListener = null;
				}
			}
		}, "Bluetooth-Inquiry");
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
					Thread.sleep(50); // Allow for a cancellation check
					if (Boolean.TRUE.equals(cancelledSearches.get(transId)))
					{
						status = DiscoveryListener.SERVICE_SEARCH_TERMINATED;
						return;
					}

					NetworkTransport transport = NetworkTransport.getInstance();
					if (transport == null)
					{
						status = DiscoveryListener.SERVICE_SEARCH_DEVICE_NOT_REACHABLE;
						return;
					}

					List<ServiceRecord> matched = transport.searchServices(
						btDev, uuidSet, discListener, transId,
						Boolean.TRUE.equals(cancelledSearches.get(transId))
					);

					if (Boolean.TRUE.equals(cancelledSearches.get(transId)))
					{
						status = DiscoveryListener.SERVICE_SEARCH_TERMINATED;
						return;
					}

					if (!matched.isEmpty())
					{
						discListener.servicesDiscovered(transId, matched.toArray(new ServiceRecord[0]));
						status = DiscoveryListener.SERVICE_SEARCH_COMPLETED;
					}
					else { status = DiscoveryListener.SERVICE_SEARCH_NO_RECORDS; }
				}
				catch (InterruptedException e) { status = DiscoveryListener.SERVICE_SEARCH_TERMINATED; }
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, DiscoveryAgent.class.getName() + ": " + "Service search error: " + e.getMessage());
					status = DiscoveryListener.SERVICE_SEARCH_DEVICE_NOT_REACHABLE;
				}
				finally
				{
					cancelledSearches.remove(transId);
					discListener.serviceSearchCompleted(transId, status);
				}
			}
		}, "Bluetooth-SvcSearch-" + transId);
		searchThread.setDaemon(true);
		searchThread.start();
		return transId;
	}

	public boolean cancelServiceSearch(int transID)
	{
		if (cancelledSearches.containsKey(transID))
		{ 
			cancelledSearches.put(transID, Boolean.TRUE);
			return true;
		}
		return false;
	}

	public String selectService(UUID uuid, int security, boolean master) throws BluetoothStateException
	{
		if (uuid == null) { throw new NullPointerException("UUID cannot be null"); }
		NetworkTransport transport = NetworkTransport.getInstance();
		if (transport == null) { return null; }

		try
		{
			// selectService may run before an inquiry has cached anything, so
			// consult the transport's live peer map instead of only the cache
			// and wait a bit since a peer's service announcement may still be
			// incoming. Solves some random first-join connection issues in
			// 4x4 Extreme Rally 3D.
			String uuidStr = uuid.toString();
			RemoteDevice[] candidates;
			synchronized (cachedDevices) { candidates = cachedDevices.toArray(new RemoteDevice[0]); }
			if (candidates.length == 0) { candidates = transport.getRemoteDevices(); }

			for (RemoteDevice dev : candidates)
			{
				javax.bluetooth.impls.NetworkTransport.ServiceInfo[] services =
					transport.waitForServices(dev.getBluetoothAddress(), uuidStr);
				if (services.length > 0)
				{
					return (services[0].isL2cap ? "btl2cap://" : "btspp://") + dev.getBluetoothAddress() + ":" + services[0].psm;
				}
			}
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, DiscoveryAgent.class.getName() + ": " + "selectService error: " + e.getMessage());
		}
		return null;
	}
}
