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
package com.jblend.graphics.sprite;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformImage;

public abstract class SpriteCanvas extends Canvas
{
	private static PlatformImage virtualScreen;
	private static Graphics virtualScreenGraphics;

	static
	{
		// As per the spec, let's make the virtual screen its own buffer, this
		// time noticeably larger than the LCD (2x width and height)
		virtualScreen = new PlatformImage(getVirtualWidth(), getVirtualHeight(), 0xFF000000);
		virtualScreenGraphics = virtualScreen.getMIDPGraphics();
	}

	private Image fbImage;
	private Graphics fbGraphics;
	private int[] palettes;
	private byte[] patternData;
	private int[] pixels;

	private int fbTx = 0, fbTy = 0;

	public SpriteCanvas(int numPalettes, int numPatterns)
	{
		super();
		this.palettes = new int[numPalettes];
		this.patternData = new byte[numPatterns * 64];
		this.pixels = new int[64];

		// SpriteCanvas (and any extensions) are expected to be full screen.
		setFullScreenMode(true);

		// The post flush draw for SpriteCanvas MUST include the framebuffer draw as well.
		postFlushDraw = new Runnable()
		{
			public void run()
			{
				// Draw FrameBuffer right before the commands bar.
				Mobile.getPlatform().getLcdFrontbufferGraphics().drawImage(fbImage, fbTx, fbTy, Graphics.TOP | Graphics.LEFT);
				if (!fullscreen || !commands.isEmpty()) { paintCommandsBar(); }
			}
		};
	}

	// SpriteCanvas paints on the virtual screen...
	protected Graphics getPaintGraphics() { return virtualScreenGraphics; }
	
	// ...and the whole virtual screen is fair game, outside the LCD.
	protected void resetPaintGraphics(Graphics g, int x, int y, int w, int h)
	{
		g.reset(0, 0, getVirtualWidth(), getVirtualHeight());
	}

	// Virtual screen has 2x the width and height of the real one.
	public static int getVirtualWidth() { return Mobile.lcdWidth << 1; }

	public static int getVirtualHeight() { return Mobile.lcdHeight << 1; }

	public void createFrameBuffer(int fw, int fh)
	{
		if(fbImage != null) { throw new IllegalStateException("FrameBuffer already exists!"); }
		if(fw > Mobile.lcdWidth || fh > Mobile.lcdHeight) { throw new IllegalArgumentException("Size is larger than the real screen"); }

		fbImage = Image.createImage(fw, fh, 0xFF000000);
		fbGraphics = (Graphics) fbImage.getGraphics();
	}

	public void disposeFrameBuffer() { fbGraphics = null; fbImage = null; }

	// Copies from the virtual screen to the currently set FrameBuffer
	public void copyArea(int sx, int sy, int fw, int fh, int tx, int ty)
	{
		if(fbImage == null) { throw new IllegalStateException("FrameBuffer is not ready!"); }
		if(sx < 0 || sy < 0) { throw new IllegalArgumentException("Invalid position received"); }
		if(fw > fbImage.getWidth() || fh > fbImage.getHeight())
		{
			throw new IllegalArgumentException("Received size larger than the FrameBuffer");
		}

		if(Mobile.getDisplay().getCurrent() != this) { return; }

		// Anything outside of the virtual screen is just discarded (hardware does the
		// same, and apps rely on it: they copy the whole screen even when the virtual
		// screen of the target handset is a couple of pixels smaller).
		int width = Math.min(fw, getVirtualWidth() - sx);
		int height = Math.min(fh, getVirtualHeight() - sy);

		if(width <= 0 || height <= 0) { return; }

		virtualScreenGraphics.copyToFrameBuffer(fbImage.getCanvas(), sx, sy, width, height, tx, ty, 0);
	}

	// This copies from an area of the virtual screen into another to allow features like scrolling
	public void copyFullScreen(int tx, int ty)
	{
		if(Mobile.getDisplay().getCurrent() != this) { return; }

		final int sx = (tx < 0) ? -tx : 0;
		final int sy = (ty < 0) ? -ty : 0;
		final int width  = getVirtualWidth() - sx;
		final int height = getVirtualHeight() - sy;

		if (width > 0 && height > 0) { virtualScreenGraphics.copyArea(sx, sy, width, height, tx, ty); }
	}

	public synchronized void drawFrameBuffer(final int tx, final int ty)
	{
		if(fbImage == null) { throw new IllegalStateException("FrameBuffer is not ready!"); }
		if(Mobile.getDisplay().getCurrent() != this) { return; }

		fbTx = tx;
		fbTy = ty;

		// Transfers the framebuffer's data to the real screen according to
		// the spec, and basically seems to be a synchronized blit to screen so
		// we must do that then clear any pending repaints. Fixes UNO, and no
		// regressions were found on GEOBLASTER ZeroX and SD Gundam Battle.
		synchronized(paintLock)
		{
			Mobile.getPlatform().getLcdFrontbufferGraphics().drawImage(fbImage, fbTx, fbTy, Graphics.TOP | Graphics.LEFT);
			if (!fullscreen && !commands.isEmpty()) { paintCommandsBar(); }
			Mobile.getDisplay().clearPendingRepaint();
			needsRepaint = false;
		}
	}

	public void setPalette(int index, int palette)
	{
		if(index >= palettes.length) { throw new ArrayIndexOutOfBoundsException("Received invalid palette index!"); }
		this.palettes[index] = palette | 0xFF000000;
	}

	public void setPattern(int index, byte[] data)
	{
		if(index * 64 >= patternData.length) { throw new ArrayIndexOutOfBoundsException("Received invalid pattern index!"); }
		if(data == null || data.length != 64) { throw new IllegalArgumentException("Pattern size is not 64!"); }
		System.arraycopy(data, 0, patternData, index * 64, data.length);
	}

	public static short createCharacterCommand(int offset, boolean transparent, int rotation, boolean isUpsideDown, boolean isRightsideLeft, int patternNo)
	{
		if (offset < 0 || offset > 7) { throw new IllegalArgumentException("Offset must be between 0 and 7"); }
		if (rotation < 0 || rotation > 3) { throw new IllegalArgumentException("Rotation must be between 0 and 3"); }
		if (patternNo < 0 || patternNo > 255) { throw new IllegalArgumentException("Pattern number must be between 0 and 255"); }

		int cmd = (offset & 0x07) << 13;
		if (transparent) { cmd |= 0x1000; }
		cmd |= (rotation & 0x03) << 10;
		if (isUpsideDown) { cmd |= 0x200; }
		if (isRightsideLeft) { cmd |= 0x100; }
		cmd |= patternNo & 0xFF;

		return (short) cmd;
	}

	public void drawBackground(short command, short x, short y)
	{
		if(Mobile.getDisplay().getCurrent() != this) { return; }

		command = (short) (command & 0xFFFF);
		int patternNo = command & 0xFF;
		int patternBase = patternNo * 64;

		if (patternBase >= patternData.length) { throw new IllegalArgumentException("Pattern index out of bounds: " + patternNo); }

		int offset = (command >> 13) & 0x7;
		int rotation = (command >> 10) & 0x3;
		boolean transparent = (command & 0x1000) != 0;
		boolean isUpsideDown = (command & 0x200) != 0;
		boolean isRightsideLeft = (command & 0x100) != 0;

		for (int y1 = 0; y1 < 8; y1++)
		{
			for (int x1 = 0; x1 < 8; x1++)
			{
				int sx = isRightsideLeft ? (7 - x1) : x1;
				int sy = isUpsideDown ? (7 - y1) : y1;

				int rx, ry;
				switch (rotation)
				{
					case 1:  rx = 7 - sy; ry = sx; break;
					case 2:  rx = 7 - sx; ry = 7 - sy; break;
					case 3:  rx = sy;     ry = 7 - sx; break;
					default: rx = sx;     ry = sy; break;
				}

				int colorId = patternData[patternBase + (y1 * 8 + x1)] & 0xFF;

				pixels[ry * 8 + rx] = palettes[(colorId + (offset * 32)) & 0xFF];
			}
		}
		// Draws directly onto the virtual screen
		virtualScreenGraphics.drawRGB(pixels, 0, 8, x * 8, y * 8, 8, 8, true);
	}

	public void drawSpriteChar(short command, short x, short y)
	{
		if (fbGraphics == null) { throw new IllegalStateException("Frame buffer has not been created yet!"); }

		command = (short) (command & 0xFFFF);
		int patternNo = command & 0xFF;
		int patternBase = patternNo * 64;

		if (patternBase >= patternData.length) { throw new IllegalArgumentException("Pattern index out of bounds: " + patternNo); }

		int offset = (command >> 13) & 0x7;
		int rotation = (command >> 10) & 0x3;
		boolean transparent = (command & 0x1000) != 0;
		boolean isUpsideDown = (command & 0x200) != 0;
		boolean isRightsideLeft = (command & 0x100) != 0;

		for (int y1 = 0; y1 < 8; y1++)
		{
			for (int x1 = 0; x1 < 8; x1++)
			{
				int sx = isRightsideLeft ? (7 - x1) : x1;
				int sy = isUpsideDown ? (7 - y1) : y1;

				int rx, ry;
				switch (rotation)
				{
					case 1:  rx = 7 - sy; ry = sx; break;
					case 2:  rx = 7 - sx; ry = 7 - sy; break;
					case 3:  rx = sy;     ry = 7 - sx; break;
					default: rx = sx;     ry = sy; break;
				}

				int colorId = patternData[patternBase + (y1 * 8 + x1)] & 0xFF;

				// Transparency IS respected on color ID 0 for Sprites.
				if (transparent && colorId == 0) { pixels[ry * 8 + rx] = 0x00000000; }
				else { pixels[ry * 8 + rx] = palettes[(colorId + (offset * 32)) & 0xFF]; }
			}
		}
		// This one draws to the FrameBuffer
		fbGraphics.drawRGB(pixels, 0, 8, x, y, 8, 8, true);
	}
}
