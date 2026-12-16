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
package javax.microedition.lcdui;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.Displayable;
import javax.microedition.midlet.MIDlet;

import javax.microedition.lcdui.Image;
import javax.microedition.media.Control;
import javax.microedition.media.Controllable;

import java.util.concurrent.atomic.AtomicReference;
import java.util.LinkedList;
import java.util.Queue;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.MobilePlatform;

import net.rim.device.api.lcdui.control.DirectionControl;
import net.rim.device.api.lcdui.control.MediaBehaviourControl;
import net.rim.device.api.lcdui.control.VirtualKeyboardControl;
import net.rim.device.api.lcdui.game.BlackBerryGameCanvas.directionControl;
import net.rim.device.api.lcdui.game.BlackBerryGameCanvas.mediaBehaviourControl;
import net.rim.device.api.lcdui.game.BlackBerryGameCanvas.virtualKeyboardControl;
import net.rim.device.api.ui.TouchEvent;

public class Display implements Controllable
{
	public static final int LIST_ELEMENT = 1;
	public static final int CHOICE_GROUP_ELEMENT = 2;
	public static final int ALERT = 3;
	public static final int COLOR_BACKGROUND = 0;
	public static final int COLOR_FOREGROUND = 1;
	public static final int COLOR_HIGHLIGHTED_BACKGROUND = 2;
	public static final int COLOR_HIGHLIGHTED_FOREGROUND = 3;
	public static final int COLOR_BORDER = 4;
	public static final int COLOR_HIGHLIGHTED_BORDER = 5;
	protected Control[] controls;

	private Displayable current;

	private final AtomicReference<Runnable> setCurrentRequest = new AtomicReference<Runnable>();
	private final AtomicReference<Runnable> paintEvent = new AtomicReference<Runnable>();

	private final Queue<Runnable> serializedEvents = new LinkedList<Runnable>();

	// Separete queue for inputs, so we don't need a separate thread for
	// this when adding/processing.
	private Queue<Runnable> inputEvents = new LinkedList<Runnable>();

	private final Object eventLock = new Object();

	private Thread eventThread;
	private Thread flashThread;

	public Display()
	{
		eventThread = new Thread(new Runnable()
		{
			@Override
			public void run() { processEvents(); }
		}, "EventProcessing-Thread");
		controls = new Control[3];
		controls[0] = new directionControl();
		controls[1] = new mediaBehaviourControl();
		controls[2] = new virtualKeyboardControl();
		eventThread.start();
	}

	// We'll use this to check whether the thread we're adding events in is the
	// Display's event thred.
	public boolean isEventThread() { return Thread.currentThread() == eventThread; }

	// MIDlet serial call queue methods
	public void callSerially(final Runnable r)
	{
		if (r == null) { return; }
		synchronized (eventLock)
		{
			serializedEvents.add(r);
			eventLock.notifyAll();
		}
	}

	// Paint events should be serialized as well (if the event queue is empty,
	// we need to notify the event processing thread to resume)
	public void postPaintRequest(final Runnable r)
	{
		if (r == null) { return; }

		synchronized (eventLock)
		{
			paintEvent.set(r);
			eventLock.notifyAll();
		}
	}

	// For Vodafone's SpriteCanvas, clears pending repaints whenever
	// drawFramebuffer is called, as that one is a synchronized blit to screen
	public void clearPendingRepaint()
	{
		synchronized (eventLock)
		{
			paintEvent.set(null);
		}
	}

	public void postInputEvent(final Runnable r)
	{
		if (r == null) { return; }
		synchronized (eventLock)
		{
			inputEvents.add(r);
			eventLock.notifyAll();
		}
	}

	public void wakeEventThread()
	{
		synchronized (eventLock) { eventLock.notifyAll(); }
	}

	private void processEvents()
	{
		Runnable call = null;
		while(true)
		{
			try
			{
				// Stop processing events when paused.
				while (Mobile.isPaused)
				{
					try { Thread.sleep(50); }
					catch(Exception e) { }
				}
	
				Runnable pendingPaint = null;
				int inputCount = 0, serialCount = 0;
	
				synchronized (eventLock)
				{
					// If we have no serial events to process, and no current displayable change, wait.
					while(Mobile.startAppPending || (serializedEvents.isEmpty() && inputEvents.isEmpty()
						&& paintEvent.get() == null  &&
						setCurrentRequest.get() == null))
					{
						try { eventLock.wait(); }
						catch (Exception e) { }
					}
	
					pendingPaint = paintEvent.getAndSet(null);
	
					// For inputs and serial calls we process only the ones that
					// were queued until this method was called.
					inputCount = inputEvents.size();
					serialCount = serializedEvents.size();
	
					/*
					 * MIDP docs don't specify anything exact on when setCurrent should be processed,
					 * it just says it is not guaranteed to happen before the "next event delivery"
					 * so let's do it right before any events.
					 */
					call = setCurrentRequest.getAndSet(null);
				}

				if(call != null)
				{
					call.run();
					synchronized (eventLock)
					{
						inputEvents.clear();
						inputCount = 0;
					}
				}
	
				// Inputs go before any other events.
				while(inputCount > 0)
				{
					Runnable inputTask = null;
					synchronized (eventLock)
					{
						inputTask = inputEvents.poll();
					}
					if (inputTask != null) { inputTask.run(); }

					inputCount--;
				}
	
				// Service paints, then serial calls
				if (pendingPaint != null) { pendingPaint.run(); }
	
				while (serialCount > 0)
				{
					Runnable pendingSerial = null;
					synchronized (eventLock)
					{
						pendingSerial = serializedEvents.poll();
					}
	
					if (pendingSerial != null) { pendingSerial.run(); }
	
					serialCount--;
				}
			}
			catch (Exception e) { Mobile.log(Mobile.LOG_WARNING, Display.class.getName() + ": " + "Error in event thread: "+ e.getMessage()); }
		}
	}

	public boolean flashBacklight(final int duration)
	{
		if(duration < 0) { throw new IllegalArgumentException("Invalid backlight duration"); }

		try
		{
			if (flashThread != null && flashThread.isAlive())
			{
				flashThread.interrupt();
				Mobile.renderLCDMask = false;
			}
			flashThread = new Thread(new Runnable()
			{
				@Override
				public void run()
				{
					Mobile.renderLCDMask = true;
					try { Thread.sleep((duration == Integer.MAX_VALUE) ? Long.MAX_VALUE : duration); } // If backlight is Int MAX_VALUE, that means it should stay on.
					catch(Exception e) {}
					Mobile.renderLCDMask = false;
				}
			});
			flashThread.start();
		}
		catch(Exception e) { Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "Failed to flash Backlight: "+ e.getMessage()); }
		return true;
	}

	public boolean vodafoneFlashBacklight(final int duration, final int offDuration, final int reps)
	{
		if(duration < 0) { throw new IllegalArgumentException("Invalid backlight duration"); }

		try
		{
			if (flashThread != null && flashThread.isAlive())
			{
				flashThread.interrupt();
				Mobile.renderLCDMask = false;
			}
			flashThread = new Thread(new Runnable()
			{
				@Override
				public void run()
				{
					for(int i = 0; i < reps; i++)
					{
						Mobile.renderLCDMask = true;
						try { Thread.sleep(duration);}
						catch(Exception e) {}

						Mobile.renderLCDMask = false;
						try { Thread.sleep(offDuration); }
						catch(Exception e) {}
					}
				}
			});
			flashThread.start();
		}
		catch(Exception e) { Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "Failed to flash Backlight: "+ e.getMessage()); }
		return true;
	}

	public int getBestImageHeight(int imageType)
	{
		if(imageType < LIST_ELEMENT || imageType > ALERT)
			{ throw new IllegalArgumentException("Invalid image type"); }

		switch(imageType)
		{
			case LIST_ELEMENT: return Mobile.getPlatform().lcdHeight / 8;
			case CHOICE_GROUP_ELEMENT: return Mobile.getPlatform().lcdHeight / 8;
			case ALERT: return Mobile.getPlatform().lcdHeight;
		}
		return Mobile.getPlatform().lcdHeight;
	}

	public int getBestImageWidth(int imageType)
	{
		if(imageType < LIST_ELEMENT || imageType > ALERT)
			{ throw new IllegalArgumentException("Invalid image type"); }

		return Mobile.getPlatform().lcdWidth;
	}

	public int getBorderStyle(boolean highlighted)
	{
		if(highlighted) { return Graphics.SOLID; }
		else { return Graphics.DOTTED; }
	}

	public int getColor(int colorSpecifier)
	{
		if(colorSpecifier < COLOR_BACKGROUND || colorSpecifier > COLOR_HIGHLIGHTED_BORDER)
			{ throw new IllegalArgumentException("Invalid color specifier"); }
		switch(colorSpecifier)
		{
			case COLOR_BACKGROUND: return Mobile.lcduiBGColor;
			case COLOR_FOREGROUND: return Mobile.lcduiTextColor;
			case COLOR_HIGHLIGHTED_BACKGROUND: return Mobile.lcduiTextColor;
			case COLOR_HIGHLIGHTED_FOREGROUND: return Mobile.lcduiBGColor;
			case COLOR_BORDER: return Mobile.lcduiStrokeColor;
			case COLOR_HIGHLIGHTED_BORDER: return Mobile.lcduiBGColor;
		}
		return 0;
	}

	public Displayable getCurrent() { return current; }

	public static Display getDisplay(MIDlet m)
	{
		if(m == null) { throw new NullPointerException("Cannot get a unique Display for a null MIDlet"); }
		return Mobile.getDisplay();
	}

	public boolean isColor() { return true; }

	public int numAlphaLevels() { return 256; }

	public int numColors() { return Integer.MAX_VALUE; }

	public void setCurrent(final Displayable next)
	{
		Runnable runnable = new Runnable()
		{
			@Override
			public void run()
			{
				Displayable prev = current;
				if (next == null || current == next) { return; }

				// displayable setup and notify
				try
				{
					if(next instanceof Alert) { ((Alert) next).setNextScreen(current); }
					
					// Make the new displayable effective
					current = next;

					// sizeChanged should be called immediately before showNotify for canvas,
					// so i'm assuming this is the place it should be called for other Displayables
					// as well.
					if (current instanceof Canvas)
					{
						current.doSizeChanged(Mobile.getPlatform().lcdWidth, Mobile.getPlatform().lcdHeight);

						// Call upon showNotify right before the new canvas is made visible (flushed
						// to screen)
						((Canvas) current).showNotify();
					}
					else if (current.width != Mobile.getPlatform().lcdWidth || current.height != Mobile.getPlatform().lcdHeight)
					{
						current.doSizeChanged(Mobile.getPlatform().lcdWidth, Mobile.getPlatform().lcdHeight);
					}

					// Call upon hideNotify right after removing the previous canvas from the display
					if (prev instanceof Canvas) { ((Canvas) prev).hideNotify(); }
				}
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "SetCurrent displayable setup and notify block failed: " + e.getMessage());
					e.printStackTrace();
				}

				// Paint displayable block
				try
				{
					if (current != next) { return; }

					// Displayables other than canvas have drawing dictated
					// entirely by us, so always force a draw to happen on
					// setCurrent through notifySetCurrent(), and explicitly
					// after the prior Displayable was hidden.
					if(!(current instanceof Canvas)) { current.notifySetCurrent(); }

					// Some apps seem to expect a repaint here? Spec does not
					// disclose whether this should be done, and doing it breaks
					// other apps, so this must be a compatibility setting.
					if(Mobile.compatRepaintOnSetCurrent)
					{
						if(current instanceof Canvas)
							{ ((Canvas) current).repaint(0, 0, current.getWidth(), current.getHeight()); }
					}
					else if(current instanceof Canvas)
					{
						// After showNotify, the platform issues a paint call
						// with a graphics object that spans the whole canvas
						// area, as per the spec.
						current.graphics.reset(0, 0, current.getWidth(), current.getHeight());
						((Canvas) current).paint(current.graphics);

						// Flush the displayable's contents to the screen. We're
						// only reading from the Displayable's image to draw to
						// the screen, so this isn't a spec violation or anything
						// like that.
						Mobile.getPlatform().flushGraphics(current.platformImage,
							0, 0, current.getWidth(), current.getHeight()
						);
					}

				}
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "SetCurrent paint block failed: " + e.getMessage());
					e.printStackTrace();
				}

				Mobile.log(Mobile.LOG_DEBUG, Display.class.getName() + ": " + "Set Current "+current.width+", "+current.height);
			}
		};

		if (Mobile.compatImmediateRepaints) { runnable.run(); }
		else
		{
			setCurrentRequest.set(runnable);
			synchronized (eventLock) { eventLock.notifyAll(); }
		}
	}

	public void setCurrent(final Alert alert, final Displayable next)
	{
		if(alert == null || next == null) { throw new NullPointerException("Cannot pass a null alert or next displayable into setCurrent(Alert, Displayable)"); }
		if(next instanceof Alert) { throw new IllegalArgumentException("Cannot pass an alert as the next screen of another alert in setCurrent(Alert, Displayable)"); }

		Runnable runnable = new Runnable()
		{
			@Override
			public void run()
			{
				Displayable prev = current;
				try
				{
					alert.setNextScreen(next);
					current = alert;
					if (prev instanceof Canvas) { ((Canvas) prev).hideNotify(); }
					if (current.width != Mobile.getPlatform().lcdWidth || current.height != Mobile.getPlatform().lcdHeight)
					{
						current.doSizeChanged(Mobile.getPlatform().lcdWidth, Mobile.getPlatform().lcdHeight);
					}
					current.notifySetCurrent();

					Mobile.log(Mobile.LOG_DEBUG, Display.class.getName() + ": " + "Set Current Alert "+current.width+", "+current.height);
				}
				catch (Exception e)
				{
					Mobile.log(Mobile.LOG_ERROR, Display.class.getName() + ": " + "Problem with setCurrent(alert, next)");
					e.printStackTrace();
				}
			}
		};

		if (Mobile.compatImmediateRepaints) { runnable.run(); }
		else
		{
			setCurrentRequest.set(runnable);
			synchronized (eventLock) { eventLock.notifyAll(); }
		}
	}

	public void setCurrentItem(final Item item)
	{
		if(item == null) { throw new NullPointerException("Item cannot be null!"); }

		Runnable runnable = new Runnable()
		{
			@Override
			public void run()
			{
				Displayable owner = item.getOwner();
				if(owner == null || owner instanceof Alert) { throw new IllegalStateException("Item does not have a valid container"); }

				Form form = (Form) owner;
				if (form != current) { setCurrent(form); }
				form.focusItem(item);

			}
		};

		if (Mobile.compatImmediateRepaints) { runnable.run(); }
		else
		{
			setCurrentRequest.set(runnable);
			synchronized (eventLock) { eventLock.notifyAll(); }
		}
	}

	public boolean vibrate(int duration)
	{
		if(duration < 0) { throw new IllegalArgumentException("Duration cannot be negative"); }
		Mobile.vibrationDuration = duration;
		Mobile.log(Mobile.LOG_DEBUG, Display.class.getName() + ": " + "Vibrate");
		return true;
	}
	
	public Control getControl(String controlType)
	{
		if(controlType.contains("DirectionControl"))       { return this.controls[0]; }
		if(controlType.contains("MediaBehaviourControl"))  { return this.controls[1]; }
		if(controlType.contains("VirtualKeyboardControl")) { return this.controls[2]; }

		return null;
	}

	public Control[] getControls()
	{
		return this.controls;
	}

	public void touchEvent(TouchEvent message)
	{
		// TODO
	}

	public class directionControl implements DirectionControl
	{
		private int directions = 0;
		
		public int getOrientation()
		{
			if(Mobile.getPlatform().lcdWidth == Mobile.getPlatform().lcdHeight) { return DirectionControl.ORIENTATION_SQUARE; }
			else if(Mobile.getPlatform().lcdWidth > Mobile.getPlatform().lcdHeight) { return DirectionControl.ORIENTATION_LANDSCAPE; }

			return DirectionControl.ORIENTATION_PORTRAIT;
		}
    
		public void setAcceptableScreenDirections(int directions) { this.directions = directions; }
	}

	public class mediaBehaviourControl implements MediaBehaviourControl
	{
		private boolean mediaEnabled = true;
		
		public void setMediaPlayerModeEnabled(boolean enabled) { this.mediaEnabled = enabled; }
		
		public boolean isMediaPlayerModeEnabled() { return this.mediaEnabled; }
	}

	public class virtualKeyboardControl implements VirtualKeyboardControl
	{
		private int kbVisibility = VirtualKeyboardControl.KEYBOARD_HIDE;
		
		public void setKeyboardVisibility(int visibility) { this.kbVisibility = visibility; }
		
		public int getKeyboardVisibility() { return this.kbVisibility; }
	}
}
