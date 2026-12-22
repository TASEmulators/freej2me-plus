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

import java.util.concurrent.atomic.AtomicBoolean;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.MobilePlatform;

public abstract class Canvas extends Displayable
{
	public static final int UP = 1;
	public static final int LEFT = 2;
	public static final int RIGHT = 5;
	public static final int DOWN = 6;
	public static final int FIRE = 8;

	public static final int GAME_A = 9;
	public static final int GAME_B = 10;
	public static final int GAME_C = 11;
	public static final int GAME_D = 12;

	public static final int KEY_NUM0 = 48;
	public static final int KEY_NUM1 = 49;
	public static final int KEY_NUM2 = 50;
	public static final int KEY_NUM3 = 51;
	public static final int KEY_NUM4 = 52;
	public static final int KEY_NUM5 = 53;
	public static final int KEY_NUM6 = 54;
	public static final int KEY_NUM7 = 55;
	public static final int KEY_NUM8 = 56;
	public static final int KEY_NUM9 = 57;
	public static final int KEY_STAR = 42;
	public static final int KEY_POUND = 35;

	public static final int KEY_SOFT_LEFT = 126;
	public static final int KEY_SOFT_RIGHT = 127;

	// SKT-specific keys. They are actually defined in Canvas like that.
	public static final int KEY_CLR = 8;
	public static final int KEY_COML = 129;
	public static final int KEY_COMC = 130;
	public static final int KEY_COMR = 131;
	public static final int KEY_UP = 141;
	public static final int KEY_LEFT = 142;
	public static final int KEY_RIGHT = 145;
	public static final int KEY_DOWN = 146;
	public static final int KEY_FIRE = 148;
	public static final int KEY_CALL = 190;
	public static final int KEY_END = 191;
	public static final int KEY_FLIP_OPEN = 192;
	public static final int KEY_FLIP_CLOSE = 193;
	public static final int KEY_VOL_UP = 194;
	public static final int KEY_VOL_DOWN = 195;

	private int barHeight;
	private int lastSizeW = -1;
	private int lastSizeH = -1;
	private boolean suppressKeyEvents = false; // For GameCanvas
	protected boolean fullscreen = false;

	// We now coalesce multiple paint calls into a single one spanning the
	// union of all the areas passed to repaint(int, int, int, int).
	protected final Object paintLock = new Object();
	protected volatile boolean needsRepaint = false;
	protected volatile boolean hasFlushedToScreen = false;
	protected int paintX, paintY, paintW, paintH;

	protected Runnable postFlushDraw = new Runnable()
	{
		@Override
		public void run()
		{
			if (!fullscreen || !commands.isEmpty()) { paintCommandsBar(); }
		}
	};


	protected Canvas()
	{
		Mobile.log(Mobile.LOG_INFO, Canvas.class.getName() + ": " + "Create Canvas:"+width+", "+height);

		barHeight = LCDUIRenderer.commandFont.getHeight();
	}

	// Constructor called by GameCanvas
	protected Canvas(boolean suppressKeys)
	{
		Mobile.log(Mobile.LOG_INFO, Canvas.class.getName() + ": " + "Create Canvas:"+width+", "+height+" suppressKeys:"+suppressKeys);

		barHeight = Font.getDefaultFont().getHeight();

		suppressKeyEvents = suppressKeys;
	}

	public int getGameAction(int keyCode) { return Mobile.getGameAction(keyCode); }

	public int getKeyCode(int gameAction)
	{
		switch(gameAction) // Look on Mobile.java for what these magic numbers mean ("J2ME Canvas standard keycodes")
		{
			case KEY_NUM2:   return Mobile.getMobileKey(14);
			case KEY_NUM8:   return Mobile.getMobileKey(17);
			case KEY_NUM4:   return Mobile.getMobileKey(15);
			case KEY_NUM6:   return Mobile.getMobileKey(16);
			case KEY_NUM5:   return Mobile.getMobileKey(18);
			case UP:         return Mobile.getMobileKey(0);
			case DOWN:       return Mobile.getMobileKey(1);
			case LEFT:       return Mobile.getMobileKey(2);
			case RIGHT:      return Mobile.getMobileKey(3);
			case FIRE:       return Mobile.getMobileKey(7);

			case GAME_A: case KEY_NUM1: return Mobile.getMobileKey(10);
			case GAME_B: case KEY_NUM3: return Mobile.getMobileKey(11);
			case GAME_C: case KEY_NUM7: return Mobile.getMobileKey(5);
			case GAME_D: case KEY_NUM9: return Mobile.getMobileKey(4);

			case KEY_NUM0:  return Mobile.getMobileKey(6);
			case KEY_STAR:  return Mobile.getMobileKey(12);
			case KEY_POUND: return Mobile.getMobileKey(13);
		}
		return 0;
	}

	// Used in SKT lcdui classes so we can put them on top of MIDP ones
	public int SKTToMIDPKey(int sktKey)
	{
		switch(sktKey)
		{
			case KEY_CLR: return 0;
			case KEY_COML: return 0;
			case KEY_COMC: return 0;
			case KEY_COMR: return 0;
			case KEY_UP: return UP;
			case KEY_LEFT: return LEFT;
			case KEY_RIGHT: return RIGHT;
			case KEY_DOWN: return DOWN;
			case KEY_FIRE: return FIRE;
			case KEY_CALL: return 0;
			case KEY_END: return 0;
			case KEY_FLIP_OPEN: return 0;
			case KEY_FLIP_CLOSE: return 0;
			case KEY_VOL_UP: return 0;
			case KEY_VOL_DOWN: return 0;
			default: return 0;
		}
	}

	public String getKeyName(int keyCode)
	{
		if(keyCode<0) { keyCode=0-keyCode; }
		switch(keyCode)
		{
			case 1: return "UP";
			case 2: return "DOWN";
			case 5: return "LEFT";
			case 6: return "RIGHT";
			case 8: return "FIRE";
			case 9: return "A";
			case 10: return "B";
			case 11: return "C";
			case 12: return "D";
			case 48: return "0";
			case 49: return "1";
			case 50: return "2";
			case 51: return "3";
			case 52: return "4";
			case 53: return "5";
			case 54: return "6";
			case 55: return "7";
			case 56: return "8";
			case 57: return "9";
			case 42: return "*";
			case 35: return "#";
		}
		return "-";
	}

	public boolean hasPointerEvents() { return true; }

	public boolean hasPointerMotionEvents() { return false; }

	public boolean hasRepeatEvents() { return true; }

	public void hideNotify() { }

	public boolean isDoubleBuffered() { return true; }

	public void keyPressed(int keyCode) { }

	public void keyReleased(int keyCode) { }

	public void keyRepeated(int keyCode) { }

	protected abstract void paint(Graphics g);

	public void pointerDragged(int x, int y) { }

	public void pointerPressed(int x, int y) { }

	public void pointerReleased(int x, int y) { }

	public void repaint() { repaint(0, 0, width, height); } // Just a full canvas repaint

	public void repaint(final int x, final int y, final int width, final int height)
	{
		// DO NOT even issue repaints when paused. Lock here too.
		while (Mobile.isPaused)
		{
			try { Thread.sleep(50); }
			catch(Exception e) { }
		}

		// Is not visible, or width/height are zero? Do nothing.
		if (!isShown() || listCommands || width <= 0 || height <= 0) { return; }
	
		// If the rectangle does not specify a visible region of the canvas,
		// do nothing.
		if (x + width <= 0 || y + height <= 0 || x >= getWidth() || y >= getHeight())
		{
			return;
		}

		if(!Mobile.compatImmediateRepaints)
		{
			boolean postEvent = false;
			synchronized (paintLock)
			{
				if (!needsRepaint)
				{
					paintX = x;
					paintY = y;
					paintW = width;
					paintH = height;
					needsRepaint = true;
					postEvent = true;
				}
				else
				{
					// Unionize clipping bounds for consecutive repaints, so
					// we don't keep stacking draw operations on top of others.
					int x2 = Math.max(paintX + paintW, x + width);
					int y2 = Math.max(paintY + paintH, y + height);
					paintX = Math.min(paintX, x);
					paintY = Math.min(paintY, y);
					paintW = x2 - paintX;
					paintH = y2 - paintY;
				}
			}
			// Schedule the paint request for later processing
			if(postEvent)
			{
				Mobile.getDisplay().postPaintRequest(new Runnable()
				{
					@Override
					public void run() { repaintRequest(); }
				});
			}
		}
		else // Immediately process the paint event
		{
			synchronized (paintLock)
			{
				paintX = x;
				paintY = y;
				paintW = width;
				paintH = height;
				needsRepaint = true;
			}
			repaintRequest();
		}
	}

	public void repaintRequest()
	{
		int renderX, renderY, renderW, renderH;

		synchronized (paintLock)
		{
			// These can be called from another thread, at any time (even if
			// the canvas is no longer visible), so ignore any repaints in
			// cases where it isn't visible
			if (!isShown() || listCommands || !needsRepaint)
			{
				needsRepaint = false;
				paintLock.notifyAll();
				return;
			}
			renderX = paintX;
			renderY = paintY;
			renderW = paintW;
			renderH = paintH;
			needsRepaint = false;
			
			// A repaint that coalesces to no pixels drawn is a no-op.
			if (renderW <= 0 || renderH <= 0 || graphics == null)
			{
				paintLock.notifyAll();
				return;
			}
		}

		try
		{
			// Get the graphics used to paint (may not be the back buffer, since
			// JBlend's SpriteCanvas and J_Phone's ACanvas have their own buffers)
			Graphics paintGraphics = getPaintGraphics();
			resetPaintGraphics(paintGraphics, renderX, renderY, renderW, renderH);
			paint(paintGraphics);
		}
		catch(NullPointerException npe)
		{
			Mobile.log(Mobile.LOG_ERROR, Canvas.class.getName() + ": " + "Null Pointer Exception in draw event: " + npe.getMessage());
			npe.printStackTrace();
			//throw new NullPointerException("Null Pointer Exception in draw event");
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, Canvas.class.getName() + ": " + "Serious Exception hit in repaint(): " + e.getMessage());
			e.printStackTrace();
		}
		finally
		{
			// Unblock any threads waiting in serviceRepaints()
			synchronized (paintLock)
			{
				paintLock.notifyAll();
			}
		}

		// Draw command bar whenever the canvas is not fullscreen and there are commands in the bar, and always queue it to draw after the flush
		Mobile.getPlatform().setPostFlushDraw(postFlushDraw);

		// There are apps like Fast and Furious that call flushGraphics in
		// the paint(graphics) statement above, so in such cases, we already
		// flushed to screen, don't double-dip here as it will cause flicker.
		if(this.hasFlushedToScreen) { this.hasFlushedToScreen = false; return; }

		Mobile.getPlatform().flushGraphics(platformImage, renderX, renderY, renderW, renderH);
		this.hasFlushedToScreen = false;
	}

	public void serviceRepaints()
	{
		// ServiceRepaints will lock when paused too.
		while (Mobile.isPaused)
		{
			try { Thread.sleep(50); }
			catch(Exception e) { }
		}

		if (!needsRepaint || !isShown()) { return; }

		// If it was called directly from the Paint/EDT Thread, process now
		// to avoid possible deadlocks. serviceRepaints is the "special case"
		// in regards to event queuing according to the spec, so this should
		// be safe.
		if (Mobile.getDisplay().isEventThread())
		{
			repaintRequest();
			return;
		}

		synchronized (paintLock)
		{
			// Block caller thread until the event thread clears the paint flag
			while (needsRepaint)
			{
				try
				{
					// Wait for a whole second before forcefully repainting
					// below. Should be way more than enough time for the EDT
					// to dispatch non-deadlocked paints on any modern system.
					paintLock.wait(1000);

					// If it timed out and still needs repaint, force a repaint
					// to occur as if it this was called from the EDT in order
					// to rescue any stalled frames.
					if (needsRepaint && isShown())
					{
						repaintRequest();
						break;
					}
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
					break;
				}
			}
		}
	}

	public void setFullScreenMode(boolean mode)
	{
		if (mode != fullscreen)
		{
			int prevW = getWidth();
			int prevH = getHeight();
			fullscreen = mode;
			if (Mobile.getDisplay() != null && isShown())
			{
				notifySizeChanged(prevW, prevH);
				repaint();
			}
		}
	}

	public void showNotify() { }

	private void notifySizeChanged(int prevW, int prevH)
	{
		int newW = getWidth();
		int newH = getHeight();
		boolean changed = (lastSizeW == -1 || lastSizeH == -1)
			? (prevW != newW || prevH != newH)
			: (lastSizeW != newW || lastSizeH != newH);
		lastSizeW = newW;
		lastSizeH = newH;
		if (changed) { sizeChanged(newW, newH); }
	}

	protected void sizeChanged(int w, int h) { }

	@Override
	public void doSizeChanged(int w, int h)
	{
		int prevW = getWidth();
		int prevH = getHeight();
		width = w;
		height = h;
		notifySizeChanged(prevW, prevH);
	}

	// Is it fullscreen? Gets full height no matter if commands exist, the bar
	// will just be drawn as an overlay in that case.
	public int getHeight() { return (height - ((!fullscreen) ? barHeight : 0)); }

	public boolean getFullScreen() { return fullscreen; }

	// Required by JBlend/J_Phone's SpriteCanvas and ACanvas, as those have their
	// own offscreen buffer and paint to it instead of the LCD backbuffer.
	protected Graphics getPaintGraphics() { return graphics; }

	protected void resetPaintGraphics(Graphics g, int x, int y, int w, int h) { g.reset(x, y, w, h); }

	protected void paintCommandsBar()
	{
		// The command bar shouldn't influence canvas drawing operations, so it's added directly to the frontBuffer after swapping.
		javax.microedition.lcdui.Graphics graphics = Mobile.getPlatform().getLcdFrontbufferGraphics();

		// Reset translation and clip for good measure
		graphics.translate(-graphics.getTranslateX(), -graphics.getTranslateY());
		graphics.setClip(0, 0, Mobile.getPlatform().lcdWidth, Mobile.getPlatform().lcdHeight);

		// Fade the command bar if there's about one second left to hide it
		long fadeStart = 1250000000L;
		float alphaFactor = 0.7f;
		if (MobilePlatform.timeToUnfocus < fadeStart && fullscreen)
		{
			alphaFactor = Math.max(0f, Math.min(0.7f, MobilePlatform.timeToUnfocus / 1250000000.0f));
		}

		LCDUIRenderer.drawCommandBar(graphics, null, commands, null, Mobile.getPlatform().lcdWidth,
			Mobile.getPlatform().lcdHeight, barHeight, alphaFactor, Mobile.lcduiBGColor, false,
			hasBackCommand() ? getBackCommandName() : "");
	}

	public void addCommand(Command cmd)	{ super.addCommand(cmd); }

	public void removeCommand(Command cmd) { super.removeCommand(cmd); }

	protected void render()
	{
		if (listCommands) { super.render(); }
		else { repaint(); }
	}

	public final boolean areKeysSuppressed() { return suppressKeyEvents; }
}
