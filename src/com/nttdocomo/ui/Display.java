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
package com.nttdocomo.ui;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.MobilePlatform;
import org.recompile.mobile.PlatformGraphics;

public class Display
{
	// Numeric Keys
	public static final int KEY_0 = 0x00;
	public static final int KEY_1 = 0x01;
	public static final int KEY_2 = 0x02;
	public static final int KEY_3 = 0x03;
	public static final int KEY_4 = 0x04;
	public static final int KEY_5 = 0x05;
	public static final int KEY_6 = 0x06;
	public static final int KEY_7 = 0x07;
	public static final int KEY_8 = 0x08;
	public static final int KEY_9 = 0x09;
	public static final int KEY_ASTERISK = 0x0a;
	public static final int KEY_POUND = 0x0b;

	// Directional Keys
	public static final int KEY_UP = 0x11;
	public static final int KEY_DOWN = 0x13;
	public static final int KEY_LEFT = 0x10;
	public static final int KEY_RIGHT = 0x12;
	public static final int KEY_SELECT = 0x14;
	public static final int KEY_LOWER_LEFT = 0x1d;
	public static final int KEY_LOWER_RIGHT = 0x1c;
	public static final int KEY_UPPER_LEFT = 0x1a;
	public static final int KEY_UPPER_RIGHT = 0x1b;

	// Soft Keys
	public static final int KEY_SOFT1 = 0x15;
	public static final int KEY_SOFT2 = 0x16;

	// Camera Keys
	public static final int KEY_CAMERA_SELECT = 0x3b;
	public static final int KEY_CAMERA_ZOOM_IN = 0x39;
	public static final int KEY_CAMERA_ZOOM_OUT = 0x3a;

	// Miscellaneous Keys
	public static final int KEY_CLEAR = 0x20;
	public static final int KEY_GPS = 0x2a;
	public static final int KEY_IAPP = 0x18;
	public static final int KEY_MAIL = 0x21;
	public static final int KEY_MEMO = 0x22;
	public static final int KEY_MY_SELECT = 0x35;
	public static final int KEY_PAGE_DOWN = 0x1f;
	public static final int KEY_PAGE_UP = 0x1e;

	// Roll Keys
	public static final int KEY_ROLL_LEFT = 0x30;
	public static final int KEY_ROLL_RIGHT = 0x31;

	// Sub Keys
	public static final int KEY_SUB1 = 0x32;
	public static final int KEY_SUB2 = 0x33;
	public static final int KEY_SUB3 = 0x34;

	// Events
	public static final int KEY_PRESSED_EVENT = 0;
	public static final int KEY_RELEASED_EVENT = 1;
	public static final int FINGER_MOVED_EVENT = 0x41;
	public static final int POINTER_MOVED_EVENT = 0x40;
	public static final int MEDIA_EVENT = 8;
	public static final int RESET_VM_EVENT = 5;
	public static final int RESUME_VM_EVENT = 4;
	public static final int TIMER_EXPIRED_EVENT = 7;
	public static final int UPDATE_VM_EVENT = 6;

	// Maximum and Minimum constants
	protected static final int MAX_OPTION_KEY = 0x3f;
	protected static final int MIN_OPTION_KEY = 0x1a;
	protected static final int MAX_VENDOR_EVENT = 127;
	protected static final int MIN_VENDOR_EVENT = 64;
	protected static final int MAX_VENDOR_KEY = 127;
	protected static final int MIN_VENDOR_KEY = 64;

	protected static volatile Frame current = null;

	// DoJa's Final Fantasy 1 port made one thing very clear: DoJa apps can simply not implement
	// Canvas.paint() at all and rely on the platform's Display refresh to flush whatever it is
	// drawing internally to the back buffer... so there's no way around it, we need a thread
	// just to flush the back buffer to the screen (when it is unlocked, of course), as
	// the prior setup of using unlock() calls as the only indicator to flush to the screen
	// was missing tons of screen updates.
	private static Thread refreshThread = null;
	private static final Object refreshLock = new Object();
	private static volatile boolean flushPending = false; // unlock() called, but not flushed yet
	private static long refreshTick = 0; // incremented after every refresh (vsync count)
	private static boolean syncCountSet = false; // Has Graphics2.syncUnlock been called yet
	private static long syncCountMark = 0; // The sync the previous syncUnlock waited for

	// Screen refresh rate in nanosecs, used to measure vsync intervals
	private static long refreshPeriodNs()
	{
		return (Mobile.limitFPS > 0 && !Mobile.isFastForwarding) ? (1000000000L / Mobile.limitFPS) : 0;
	}

	// Graphics2's getSyncUnlockInterval() uses this to report refresh rate.
	public static int getRefreshIntervalMs() { return (int) ((refreshPeriodNs() + 500L) / 1000L); }
	
	// Graphics2's syncUnlock needs to return how many vsyncs were waited for,
	// so this method waits for them and returns how many.
	public static int waitForSync(final int interval)
	{
		if (interval <= 0) { throw new IllegalArgumentException("interval must be greater than 0: " + interval); }

		startRefresh();

		synchronized (refreshLock)
		{
			// The first call of an i-Appli behaves like interval 1, as the
			// spec says: there is no previous sync to count from yet.
			final int effective = syncCountSet ? interval : 1;
			final long origin = syncCountSet ? syncCountMark : refreshTick;

			long target = origin + effective;
			if (refreshTick >= target) { target = refreshTick + 1; } // sync gone, take the next

			while (refreshTick < target)
			{
				try { refreshLock.wait(); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); return 0; }
			}

			syncCountSet = true;
			syncCountMark = target;

			return (int) Math.min(target - origin, Integer.MAX_VALUE);
		}
	}

	private static void startRefresh()
	{
		if (refreshThread != null && refreshThread.isAlive()) { return; }

		final long period = refreshPeriodNs();

		refreshThread = new Thread(new Runnable()
		{
			public void run()
			{
				long nextRefresh = System.nanoTime();

				while (true)
				{
					nextRefresh += period;

					final long wait = nextRefresh - System.nanoTime();
					if (wait > 0)
					{
						try { Thread.sleep(wait / 1000000L, (int) (wait % 1000000L)); }
						catch (InterruptedException e) { return; }
					}
					else { nextRefresh = System.nanoTime(); } // fell behind, so resync

					// This is pretty much what unlock() did in PlatformGraphics
					// before... 
					if (Mobile.isPaused || MobilePlatform.appTerminated) { continue; }
			
					final Frame frame = current;
					if (frame == null) { continue; }

					try
					{
						if (frame instanceof Canvas)
						{
							// A locked Graphics is the app asking for double
							// buffering, don't show the buffer until unlocked.
							synchronized (refreshLock)
							{
								if (!flushPending && PlatformGraphics.isDoJaLocked()) { continue; }
							}
				
							final Canvas canvas = (Canvas) frame;
							if (canvas.labelVisible) { Mobile.getPlatform().setPostFlushDraw(canvas.postFlushDraw); }
						}
				
						Mobile.getPlatform().flushGraphics(frame.platformImage, 0, 0, frame.getWidth(), frame.getHeight());
	
						// Stop updating the display if paused.
						if (!Mobile.isPaused)
						{ 
							synchronized (refreshLock)
							{
								flushPending = false;
								refreshTick++;
								refreshLock.notifyAll();
							}
						}
					}
					catch (Exception e)
					{
						Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "DoJa refresh failed: " + e.getMessage());
						e.printStackTrace();
					}
				}
			}
		}, "DoJa-DisplayRefresh");
		refreshThread.setDaemon(true);
		refreshThread.start();
	}

	// Called as soon as an unlock must result in a flush to the screen.
	public static void flagFlush()
	{
		synchronized (refreshLock) { flushPending = true; refreshLock.notifyAll(); }
	}

	// lock/unlock flush synchronization, so apps cannot stomp through a flush
	// by unlocking and immediately locking again.
	public static void waitForFlush()
	{
		// Nothing is ever presented before there is a current frame
		if (!flushPending || current == null) { return; }

		final long deadline = System.nanoTime() + (2 * refreshPeriodNs());

		synchronized (refreshLock)
		{
			while (flushPending && !Mobile.isPaused && !MobilePlatform.appTerminated)
			{
				final long left = (deadline - System.nanoTime()) / 1000000L;
				if (left <= 0) { return; }
				try { refreshLock.wait(left); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
			}
		}
	}

	public void postInputEvent(final Runnable r)
	{
		if(r != null) { r.run(); }
	}

	public static Frame getCurrent() { return current; }

	public static int getHeight() { return MobilePlatform.lcdHeight; }

	public static int getWidth() { return MobilePlatform.lcdWidth; }

	public static boolean isColor() { return true; }

	public static int numColors() { return Integer.MAX_VALUE; }

	public static synchronized void setCurrent(final Frame frame)
	{
		if (frame == null) { throw new NullPointerException("Frame cannot be null."); }
		if (frame instanceof Dialog) { throw new IllegalArgumentException("Cannot set a dialog as the current frame."); }

		startRefresh();

		Frame prev = current;
		if (frame == prev) { return; }

		current = frame;

		try
		{
			// Star requires initializing the canvas before any paint.
			if (current instanceof Canvas && Mobile.DoJaVersion > 51)
			{
				Canvas canvas = (Canvas) current;
				canvas.initStar();
				if(Mobile.compatRepaintOnSetCurrent) { canvas.repaint(); }
			}
			
			// Unlike MIDP, don't flush to screen. As Doja states: "if a frame
			// transition occurs while the buffer has not yet been flushed, the
			// state of the canvas when it is next displayed is device
			// dependent".
			// 
			// So we're extending that for everything (other Frame types are
			// implemented by FJ2ME+ itself), and don't explicitly flush
			// because that's the Refresh Thread's job.
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "SetCurrent init block failed: " + e.getMessage());
			e.printStackTrace();
		}

		Mobile.log(Mobile.LOG_DEBUG, Display.class.getName() + ": " + "DoJa Set Current "+current.getWidth()+", "+current.getHeight());
	}
}
