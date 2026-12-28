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
package org.recompile.mobile;

import com.mascotcapsule.micro3d.v3.AffineTrans;
import com.mascotcapsule.micro3d.v3.Effect3D;
import com.mascotcapsule.micro3d.v3.Figure;
import com.mascotcapsule.micro3d.v3.FigureLayout;
import com.mascotcapsule.micro3d.v3.Graphics3D;
import com.mascotcapsule.micro3d.v3.Light;
import com.mascotcapsule.micro3d.v3.Texture;
import com.mascotcapsule.micro3d.v3.Vector3D;
import com.nokia.mid.ui.DirectGraphics;
import com.nttdocomo.ui.UIException;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;

import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.game.Sprite;

public abstract class PlatformGraphics implements DirectGraphics,
	com.jblend.graphics.j3d.Graphics3D, com.motorola.graphics.j3d.Graphics3D,
	com.nttdocomo.opt.ui.j3d.Graphics3D, com.vodafone.v10.graphics.j3d.Graphics3D,
	com.nec.mascotcapsule.v3.Graphics3D, com.j_phone.amuse.j3d.Graphics3D
{
	// Gaussian blur kernel (7x7) for Motorola's FunLights
	protected static final byte[] gaussianKernel =
	{
		1,  2,  3,  2,  1, 0, 0,
		2,  5,  8,  5,  2, 0, 0,
		3,  8, 12,  8,  3, 0, 0,
		2,  5,  8,  5,  2, 0, 0,
		1,  2,  3,  2,  1, 0, 0,
		0,  0,  0,  0,  0, 0, 0,
		0,  0,  0,  0,  0, 0, 0
	};

	// Scale factor
	private static final int GAUSSIAN_SCALE_FACTOR = 159;

	// Anchoring constants
	public static final int HCENTER  = 1;
	public static final int VCENTER  = 2;
	public static final int LEFT     = 4;
	public static final int RIGHT    = 8;
	public static final int TOP      = 16;
	public static final int BOTTOM   = 32;
	public static final int BASELINE = 64;

	// Border Stroke Styles
	public static final int SOLID    = 0;
	public static final int DOTTED   = 1;

	/*
	 * DirectGraphics rotations are counter-clockwise compared to MIDP's clockwise, flipping
	 * an image horizontally is done by multiplying its height or width scale
	 * by -1 respectively. Flipping vertically is the same as flipping horizontally,
	 * and then rotating by 180 degrees.
	 */
	private static final short HV    = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.FLIP_VERTICAL;
	private static final short HV90  = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.FLIP_VERTICAL | DirectGraphics.ROTATE_90;
	private static final short HV180 = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.FLIP_VERTICAL | DirectGraphics.ROTATE_180;
	private static final short HV270 = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.FLIP_VERTICAL | DirectGraphics.ROTATE_270;
	private static final short H90   = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.ROTATE_90;
	private static final short H180  = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.ROTATE_180;
	private static final short H270  = DirectGraphics.FLIP_HORIZONTAL | DirectGraphics.ROTATE_270;
	private static final short V90   = DirectGraphics.FLIP_VERTICAL | DirectGraphics.ROTATE_90;
	private static final short V180  = DirectGraphics.FLIP_VERTICAL | DirectGraphics.ROTATE_180;
	private static final short V270  = DirectGraphics.FLIP_VERTICAL | DirectGraphics.ROTATE_270;

	/*
	 * DoJa Constants
	 */

	// Colors
	public static final int BLACK   = 0;    // (0x00, 0x00, 0x00)
	public static final int BLUE    = 1;    // (0x00, 0x00, 0xff)
	public static final int LIME    = 2;    // (0x00, 0xff, 0x00)
	public static final int AQUA    = 3;    // (0x00, 0xff, 0xff)
	public static final int RED     = 4;    // (0xff, 0x00, 0x00)
	public static final int FUCHSIA = 5;    // (0xff, 0x00, 0xff)
	public static final int YELLOW  = 6;    // (0xff, 0xff, 0x00)
	public static final int WHITE   = 7;    // (0xff, 0xff, 0xff)
	public static final int GRAY    = 8;    // (0x80, 0x80, 0x80)
	public static final int NAVY    = 9;    // (0x00, 0x00, 0x80)
	public static final int GREEN   = 10;   // (0x00, 0x80, 0x00)
	public static final int TEAL    = 11;   // (0x00, 0x80, 0x80)
	public static final int MAROON  = 12;   // (0x80, 0x00, 0x00)
	public static final int PURPLE  = 13;   // (0x80, 0x00, 0x80)
	public static final int OLIVE   = 14;   // (0x80, 0x80, 0x00)
	public static final int SILVER  = 15;   // (0xc0, 0xc0, 0xc0)

	// flip modes
	public static final int FLIP_NONE = 0;
	public static final int FLIP_HORIZONTAL = 1;
	public static final int FLIP_VERTICAL = 2;
	public static final int FLIP_ROTATE = 3;
	public static final int FLIP_ROTATE_LEFT = 4;
	public static final int FLIP_ROTATE_RIGHT = 5;
	public static final int FLIP_ROTATE_RIGHT_HORIZONTAL = 6;
	public static final int FLIP_ROTATE_RIGHT_VERTICAL = 7;

	// com.nttdocomo.opt.ui.Graphics2 variables
	protected PixelBlender pixBlender;
	protected int srcRatio = 255, dstRatio = 255;

	// FPS Counter variables
	private static int frameCount = 0;
	private static volatile long lastFpsTime = System.nanoTime();
	private static volatile int fps = 0;

	// Graphics context variables
	protected BufferedImage canvas;
	protected Graphics2D gc;
	protected int canvasWidth;
	protected int canvasHeight;
	protected int[] canvasData;
	protected PlatformImage baseImage;
	protected boolean fastBlit;

	protected int translateX = 0;
	protected int translateY = 0;
	protected int clipX = 0;
	protected int clipY = 0;
	protected int clipWidth = 0;
	protected int clipHeight = 0;

	protected int resetTransX = 0;
	protected int resetTransY = 0;
	private boolean firstReset = true;

	protected int color = 0xFF000000;
	// DoJa background color defaults to white, the spec requires it to contrast with the context's
	protected int dojaClearColor = 0xFFFFFFFF;
	protected Font font = Font.getDefaultFont();
	protected com.nttdocomo.ui.Font dojaFont = com.nttdocomo.ui.Font.getDefaultFont();
	protected int strokeStyle = SOLID;

	protected static volatile int dojaLockCount = 0;
	protected int dojaflipMode = 0;
	protected boolean usePictoColor = false;
	protected boolean contextDisposed = false;

	// TODO: What is the chance of a fillPolygon call being issued for a polygon with more than 32 points?
	private final int[] intersections = new int[33];

	private static final String ffIndicator = "▶▶";
	private static final String pauseIndicator = "PAUSED!";

	private static final Font HUDFont = new Font(Font.FACE_MONOSPACE, Font.STYLE_BOLD, Font.SIZE_LARGE);

	// Graphics3D context variables
	protected Graphics3D mcv3gc = null; // Since this is managed by this PlatformGraphics, we bind and never release.
	protected AffineTrans[] viewTrans = null;
	protected Texture[] mcv3textures = null;
	protected int mcv3ActiveTextureIdx = 0;
	protected Texture mcv3envMap = null;
	protected FigureLayout mcv3layout = new FigureLayout();
	protected Effect3D mcv3effect = new Effect3D();
	protected Light mcv3light = new Light();

	public PlatformGraphics(PlatformImage image)
	{
		this.baseImage = image;
		canvas = image.getCanvas();
		gc = canvas.createGraphics();

		canvasWidth = canvas.getWidth();
		canvasHeight = canvas.getHeight();

		canvasData = ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();

		// REPLACE is the default blend operation for everyone, only DoJa can
		// change it to ADD or SUB.
		pixBlender = getPixelBlender(com.nttdocomo.opt.ui.Graphics2.OP_REPL);

		setClip(0, 0, canvasWidth, canvasHeight);
		gc.setFont(font.awtFont);
		setColor(color);

		gc.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
	}

	public void reset() // Internal use method, resets the Graphics object to its inital values
	{
		reset(0, 0, canvasWidth, canvasHeight);
	}

	public void reset(int clipx, int clipy, int clipw, int cliph) // Internal use method, resets the Graphics object to its inital values
	{
		if(firstReset) // Save the translation state prior to the very first graphics reset, so it can be restored later (Jars may use this to set their fixed drawing position)
		{
			resetTransX = getTranslateX();
			resetTransY = getTranslateY();
			firstReset = false;
		}
		if(!Mobile.compatTranslateToOriginOnReset) { setOrigin(resetTransX, resetTransY); }
		else { setOrigin(0, 0); }

		setClip(clipx, clipy, clipw, cliph);
		setColor(0,0,0);
		setFont(Font.getDefaultFont());
		setStrokeStyle(SOLID);
	}

	public Graphics2D getGraphics2D() { return gc; }

	public BufferedImage getCanvas() { return canvas; }

	public int[] getFrameBuffer() { return canvasData; }

	public void clearRect(int x, int y, int width, int height)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		int tmpColor = color;
		setColor(dojaClearColor);
		fillRect(x, y, width, height);
		setColor(tmpColor);
	}

	public void copyArea(int x_src, int y_src, int width, int height, int x_dest, int y_dest, int anchor)
	{
		x_src += getTranslateX();
		y_src += getTranslateY();

		x_dest = AnchorX(x_dest, width, anchor);
		y_dest = AnchorY(y_dest, height, anchor);

		// Check if the source area is within bounds before doing any draw operations
		if (x_src < 0 || y_src < 0 ||
			x_src + width > canvasWidth ||
			y_src + height > canvasHeight) {
			throw new IllegalArgumentException("Source area exceeds the bounds of the graphics object.");
		}

		/*
		 * A neat trick here is that we don't need to check for types, as the copied
		 * subregion will always have the same data type as the original canvas it
		 * was copied from, be it INT_RGB, INT_ARGB, etc.
		 */
		final int x0 = (x_dest < 0) ? -x_dest : 0;
		final int x1 = Math.min(width, canvasWidth - x_dest);
		if (x1 <= x0) { return; }
		final int span = x1 - x0;

		// Does the destination region overlap the source? If so, the direction
		// that the rows are copied must be reversed as to not corrupt data.
		final boolean reverseRows = (y_dest > y_src) &&
			(y_dest < y_src + height) && (y_src < y_dest + height);
			
		int srcRow = (y_src * canvasWidth) + x_src + x0;
		int dstRow = (y_dest * canvasWidth) + x_dest + x0;
			
		if (reverseRows)
		{
			srcRow += (height - 1) * canvasWidth;
			dstRow += (height - 1) * canvasWidth;
			for (int j = height - 1; j >= 0; j--)
			{
				final int dy = y_dest + j;
				if (dy >= 0 && dy < canvasHeight)
				{
					System.arraycopy(canvasData, srcRow, canvasData, dstRow, span);
				}
				srcRow -= canvasWidth;
				dstRow -= canvasWidth;
			}
		}
		else
		{
			for (int j = 0; j < height; j++)
			{
				final int dy = y_dest + j;
				if (dy >= 0 && dy < canvasHeight)
				{
					System.arraycopy(canvasData, srcRow, canvasData, dstRow, span);
				}
				srcRow += canvasWidth;
				dstRow += canvasWidth;
			}
		}
	}

	// Basically same as copyArea, but copies from one image to another, instead of operating on the same image
	public void copyToFrameBuffer(BufferedImage frameBuffer, int x_src, int y_src, int width, int height, int x_dest, int y_dest, int anchor)
	{
		if (frameBuffer == null) { return; }

		x_dest = AnchorX(x_dest, width, anchor);
		y_dest = AnchorY(y_dest, height, anchor);

		x_src += getTranslateX();
		y_src += getTranslateY();

		if (x_src < 0 || y_src < 0 ||
			x_src + width > canvasWidth ||
			y_src + height > canvasHeight) {
			throw new IllegalArgumentException("Source area exceeds the bounds of the graphics object.");
		}

		final int[] fbPixels = ((DataBufferInt) frameBuffer.getRaster().getDataBuffer()).getData();
		final int fbWidth  = frameBuffer.getWidth();
		final int fbHeight = frameBuffer.getHeight();
			
		final int x0 = (x_dest < 0) ? -x_dest : 0;
		final int x1 = Math.min(width, fbWidth - x_dest);
		if (x1 <= x0) { return; }
		final int span = x1 - x0;

		// Same overlap guard as copyArea, because this has the same pitfalls.
		final boolean reverseRows = (y_dest > y_src) &&
			(y_dest < y_src + height) && (y_src < y_dest + height);
			
		int srcRow = (y_src * canvasWidth) + x_src + x0;
		int dstRow = (y_dest * fbWidth) + x_dest + x0;
			
		if (reverseRows)
		{
			srcRow += (height - 1) * canvasWidth;
			dstRow += (height - 1) * fbWidth;
			for (int j = height - 1; j >= 0; j--)
			{
				final int dy = y_dest + j;
				if (dy >= 0 && dy < fbHeight)
				{
					System.arraycopy(canvasData, srcRow, fbPixels, dstRow, span);
				}
				srcRow -= canvasWidth;
				dstRow -= fbWidth;
			}
		}
		else
		{
			for (int j = 0; j < height; j++)
			{
				final int dy = y_dest + j;
				if (dy >= 0 && dy < fbHeight)
				{
					System.arraycopy(canvasData, srcRow, fbPixels, dstRow, span);
				}
				srcRow += canvasWidth;
				dstRow += fbWidth;
			}
		}
	}

	public void copyToFrameBuffer(Image frameBuffer, int x_src, int y_src, int width, int height, int x_dest, int y_dest, int anchor)
	{
		copyToFrameBuffer(frameBuffer.getCanvas(), x_src, y_src, width, height, x_dest, y_dest, anchor);
	}

	public void copyToFrameBuffer(com.nttdocomo.ui.Image frameBuffer, int x_src, int y_src, int width, int height, int x_dest, int y_dest, int anchor)
	{
		copyToFrameBuffer(frameBuffer.getCanvas(), x_src, y_src, width, height, x_dest, y_dest, anchor);
	}

	public void drawChar(char character, int x, int y, int anchor)
	{
		drawString(Character.toString(character), x, y, anchor);
	}

	public void drawChars(char[] data, int offset, int length, int x, int y, int anchor)
	{
		char[] str = new char[length];
		for(int i=offset; i<offset+length; i++)
		{
			if(i>=0 && i<data.length)
			{
				str[i-offset] = data[i];
			}
		}
		drawString(new String(str), x, y, anchor);
	}

	public void drawImage(Image image, int x, int y, int anchor)
	{
		if(image == null) { throw new NullPointerException("Image cannot be null"); }

		if (anchor != 0)
		{
			int hAlign = anchor & (LEFT | HCENTER | RIGHT);
			int vAlign = anchor & (TOP | BOTTOM | BASELINE | VCENTER);

			// no hAlign flag set? Default to LEFT
			if(hAlign == 0) { hAlign = LEFT; anchor |= LEFT; }
			// no vAlign flag set? Default to TOP
			if(vAlign == 0) { vAlign = TOP; anchor |= TOP; }

			if (hAlign != LEFT && hAlign != HCENTER && hAlign != RIGHT)
			{
				throw new IllegalArgumentException("Invalid horizontal anchor");
			}
			if (vAlign != TOP && vAlign != BOTTOM && vAlign != BASELINE && vAlign != VCENTER)
			{
				throw new IllegalArgumentException("Invalid vertical anchor");
			}
			if (anchor != (hAlign | vAlign))
			{
				throw new IllegalArgumentException("Invalid anchor combination:" + anchor + " " + hAlign + " " + vAlign);
			}
		}

		x = AnchorX(x, image.getWidth(), anchor);
		y = AnchorY(y, image.getHeight(), anchor);

		drawRGB(image.getDataBuffer(), 0, image.getWidth(), x, y, image.getWidth(), image.getHeight(), image.hasAlpha());
	}

	public void drawImage(Image image, int x, int y)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		drawImage(image, x, y, 0);
	}

	public void flushGraphics(PlatformImage image, int x, int y, int width, int height)
	{
		// called by MobilePlatform.flushGraphics/repaint
		try
		{
			fastBlit = (/*!Mobile.renderLCDMask || */ Mobile.maskIndex == 0) && !Mobile.funLightsEnabled;

			if(fastBlit && image.getDataBuffer() == canvasData)
			{
				return; // No need to copy anything, they're already the same
			}
			
			if(fastBlit && x == 0 && y == 0 && width == canvasWidth && height == canvasHeight)
			{
				/*
				 * If the area to be drawn is the whole canvas, and no special treatment
				 * has to be done to the image, we can copy the whole image data into the FrontBuffer
				 * at once and return early.
				 *
				 * The canvas is always positive-sized and positioned at (0,0), so we don't even
				 * need to do any of the checks below.
				 */
				System.arraycopy(image.getDataBuffer(), 0, canvasData, 0, canvasData.length);
				return;
			}

			/*
			 * We don't need to check for clipping or translation here, the frontBuffer
			 * is always at (0,0) and has a clip region equal to the canvas dimensions.
			 *
			 * A simple check against the image bounds is enough
			 */
			if(x < 0) { x = 0; }
			if(y < 0) { y = 0; }
			if(width + x > canvasWidth)   { width = canvasWidth - x; }
			if(height + y > canvasHeight) { height = canvasHeight - y; }

			int[] overlayData = null;

			// This one is rather costly, as it has to draw overlays on the corners of the screen with gaussian filtering applied.
			if(Mobile.funLightsEnabled)
			{
				overlayData = new int[width * height];
				drawFunLights(overlayData, width, height);
			}

			int destRowIndex, srcRowIndex, i, j;
			// Render the resulting image
			for (j = y; j < y + height; j++)
			{
				// If there's no masking or overlay needed, we can copy a whole row at once, which is faster
				if(fastBlit)
				{
					destRowIndex = j * canvasWidth + x;
					srcRowIndex = j * image.getWidth() + x;
					System.arraycopy(image.getDataBuffer(), srcRowIndex, canvasData, destRowIndex, width);
				}
				else
				{
					destRowIndex = j * canvasWidth;
					srcRowIndex = j * image.getWidth();

					for (i = x; i < x + width; i++)
					{
						// Only apply the backlight mask if Display, nokia's DeviceControl, or others request it for backlight effects.
						canvasData[destRowIndex + i] = image.getDataBuffer()[srcRowIndex + i] & Mobile.lcdMaskColors[Mobile.maskIndex]; //(Mobile.renderLCDMask ? Mobile.lcdMaskColors[Mobile.maskIndex] : 0xFFFFFFFF);

						// If funLights overlay is requested by the game, apply its pixels to the screen area
						if(Mobile.funLightsEnabled) { canvasData[destRowIndex + i] = pixBlender.blendPixels(overlayData[srcRowIndex + i], canvasData[destRowIndex + i]); }
					}
				}
			}
		}
		catch (Exception e)
		{
			// Games can try to render offscreen even at the correct resolution, so this makes more sense as a debug log
			Mobile.log(Mobile.LOG_DEBUG, PlatformGraphics.class.getName() + ": " + "flushGraphics:"+e.getMessage());
		}
	}

	public void drawRegion(Image image, int subx, int suby, int subw, int subh, int transform, int x, int y, int anchor)
	{
		if(subw == 0 || subh == 0) { return; }

		if (image == null) { throw new NullPointerException("Source image cannot be null"); }

		if (subx < 0 || suby < 0 || subx + subw > image.getWidth() || suby + subh > image.getHeight())
		{
			throw new IllegalArgumentException("Source region is out of bounds");
		}

		if(Mobile.compatSiemensFriendlyDrawing)
		{
			if(getTranslateX() < 0) { x -= getTranslateX(); }
			if(getTranslateY() < 0) { y -= getTranslateY(); }
		}

		if(transform == 0)
		{
			x = AnchorX(x, subw, anchor);
			y = AnchorY(y, subh, anchor);
			drawRGB(image.getDataBuffer(), subx + (suby * image.getWidth()), image.getWidth(), x, y, subw, subh, image.hasAlpha());
		}
		else
		{
			transform = mapTransToDoJa(transform);

			boolean rotate90 = (transform == FLIP_ROTATE_RIGHT ||
				transform == FLIP_ROTATE_LEFT ||
				transform == FLIP_ROTATE_RIGHT_VERTICAL ||
				transform == FLIP_ROTATE_RIGHT_HORIZONTAL);

			int destw = rotate90 ? subh : subw;
			int desth = rotate90 ? subw : subh;

			x = AnchorX(x, destw, anchor);
			y = AnchorY(y, desth, anchor);

			drawTransformedImage(image.getDataBuffer(), x, y, destw, desth, subx, suby, subw, subh, transform, image.getWidth());
		}
	}

	public void drawRegion(Image image, int subx, int suby, int subw, int subh, int transform, int x, int y, int width_dest, int height_dest, int anchor, int stretch_quality)
	{
		if(subw == 0 || subh == 0) { return; }

		Mobile.log(Mobile.LOG_WARNING, PlatformGraphics.class.getName() + ": " + "drawRegion B is untested!");
		
		// drawTransformedImage should calculate the proper anchoring here, as there may
		// be scaling involved.
		final boolean rotate90 = (transform & 0x04) != 0;
		transform = mapTransToDoJa(transform);

		int destw = rotate90 ? height_dest : width_dest;
		int desth = rotate90 ? width_dest : height_dest;

		int drawX = AnchorX(x, destw, anchor);
		int drawY = AnchorY(y, desth, anchor);

		drawTransformedImage(image.getDataBuffer(), drawX, drawY, destw, desth, subx, suby, subw, subh, transform, image.getWidth());
	}

	public void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height, boolean processAlpha)
	{
		if (width <= 0 || height <= 0) { return; }
		if (rgbData == null) { throw new NullPointerException("RGB Data array is null"); }
		if (offset < 0 || offset >= rgbData.length) { throw new ArrayIndexOutOfBoundsException("Invalid offset for RGB Data"); }

		x += translateX;
		y += translateY;

		final int clipX = Math.max(0, getClipX() + translateX);
		final int clipY = Math.max(0, getClipY() + translateY);
		final int clipWidth = Math.min(canvasWidth, getClipWidth() + getClipX() + translateX);
		final int clipHeight = Math.min(canvasHeight, getClipHeight() + getClipY() + translateY);

		if(Mobile.compatDoNotTranslateDrawRGB && (y > clipHeight && x + width > clipWidth))
		{
			x -= translateX;
			y -= translateY;
		}

		if(y + height > clipHeight) { height = clipHeight - y; }
		if(x + width > clipWidth)   { width = clipWidth - x; }

		/* If width or height ended up as zero, we can exit early */
		if (width <= 0 || height <= 0) { return; }

		final int icache = (x >= clipX) ? 0 : (clipX - x);
		final int jcache = (y >= clipY) ? 0 : (clipY - y);

		// If the starting position has been made to start beyond the clip area,
		// we have nothing to draw.
		final int spanWidth = width - icache;
		if (spanWidth <= 0 || jcache >= height) { return; }

		int rowStart = offset + (jcache * scanlength);
		int destRowStart = ((y + jcache) * canvasWidth) + x;
		
		// If we don't need to process alpha, copy opaque masked colors directly
		// into the framebuffer. Saves having to do if checks for every pixel.
		if (!processAlpha)
		{
			for (int j = jcache; j < height; j++)
			{
				int sIdx = rowStart + icache;
				int dIdx = destRowStart + icache;
				final int endIdx = sIdx + spanWidth;
				
				while (sIdx < endIdx) {canvasData[dIdx++] = rgbData[sIdx++] | 0xFF000000; }
				
				rowStart += scanlength;
				destRowStart += canvasWidth;
			}
		}
		else
		{
			for (int j = jcache; j < height; j++)
			{
				int sIdx = rowStart + icache;
				int dIdx = destRowStart + icache;
				final int endIdx = sIdx + spanWidth;
				
				while (sIdx < endIdx)
				{
					final int srcPixel = rgbData[sIdx++];
					final int alpha = srcPixel >>> 24;
				
					if (alpha != 0)
					{
						if (alpha == 255) { canvasData[dIdx] = srcPixel; }
						else { canvasData[dIdx] = pixBlender.blendPixels(srcPixel, canvasData[dIdx]); }
					}
					dIdx++;
				}
				
				rowStart += scanlength;
				destRowStart += canvasWidth;
			}
		}
	}

	public void drawLine(int x1, int y1, int x2, int y2)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		x1 += translateX;
		x2 += translateX;
		y1 += translateY;
		y2 += translateY;

		final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
		final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
		final int clipWidth = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
		final int clipHeight = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

		int dx = Math.abs(x2 - x1);
		int dy = Math.abs(y2 - y1);

		// This is basically a slightly modified bresenham algorithm

		int sx = (x1 < x2) ? 1 : -1; // Step in x direction
		int sy = (y1 < y2) ? 1 : -1; // Step in y direction
		int err = dx - dy; // Error value

		int curPixel = 0; // Used only for DOTTED style lines
		while(true)
		{
			// Paint the pixel if the stroke style is dotted and the current position matches, or if it's just plain solid
			if(x1 >= clipX && x1 < clipWidth && y1 >= clipY && y1 < clipHeight &&
			((strokeStyle == DOTTED && (curPixel & 3) <= 1) || strokeStyle == SOLID))
			{
				if(!Mobile.isDoJa && getAlphaComponent() == 255) { canvasData[y1*canvasWidth+x1] = color; }
				else
				{
					canvasData[y1*canvasWidth+x1] = pixBlender.blendPixels(color, canvasData[y1*canvasWidth+x1]);
				}
			}

			if (x1 == x2 && y1 == y2) { break; } // Line is now fully drawn, so jump out

			int err2 = err << 1;
			if (err2 > -dy)
			{
				err -= dy;
				x1 += sx;
			}
			if (err2 < dx)
			{
				err += dx;
				y1 += sy;
			}
			curPixel++;
		}
	}

	public void drawArc(int x, int y, int width, int height, int startAngle, int arcAngle)
	{
		if (contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		// Java's coordinate system has positive angles moving counter-clockwise
		arcAngle = -arcAngle;
		startAngle = -startAngle;

		// Cap these to 360 degrees, otherwise we'll overdraw semi-transparent
		// arcs. It also shouldn't matter whether the angle is positive or
		// negative, it just gets clamped to a full circle anyway.
		if (arcAngle > 360 || arcAngle < -360) { arcAngle = 360; }

		width += 1;
		height += 1;

		x += translateX;
		y += translateY;

		final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
		final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
		final int clipWidth = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
		final int clipHeight = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

		// This works similarly to Bresenham's midpoint circle algorithm.
		//
		// The number of steps must account for the maximum dimension and arc
		// span, otherwise we get gaps and risk overdraws on oblique ovals.
		//
		// The magic "45" here is just the ideal step density divider of pi/4.
		// Any lower and it causes overdraw, any bigger and gaps show up.
		final int steps = Math.max(Math.abs(arcAngle),
			(Math.max(width, height) * Math.abs(arcAngle)) / 45);

		// If we don't have at least one step to be drawn, return outright.
		if (steps <= 0) { return; }

		// Same notation as fillArc here, for better consistency between both
		final int AFP_SHIFT = 15;

		final int centerX = (x << 1) + width;
		final int centerY = (y << 1) + height;
		final int radiusX = width;
		final int radiusY = height;

		final int startAngleRad = fastToRadians(startAngle);
		final int endAngleRad = fastToRadians(startAngle + arcAngle) - startAngleRad;
		final int angleStep = endAngleRad / steps;

		// DDA, because cos/sin in the inner loop is expensive.
		// Get only the increments for each step as well as starting values, and
		// do simple FP operations inside the loop.
		final int stepCos = fpCos(angleStep) >> (16 - AFP_SHIFT);
		final int stepSin = fpSin(angleStep) >> (16 - AFP_SHIFT);

		int fillCos = fpCos(startAngleRad) >> (16 - AFP_SHIFT);
		int fillSin = fpSin(startAngleRad) >> (16 - AFP_SHIFT);

		// To prevent overdraw here, all we need to do is track the prior pixel.
		int lastFillX = -1;
		int lastFillY = -1;

		boolean isOpaque = !Mobile.isDoJa && getAlphaComponent() == 255;
		int curPixel = 0; // Used only for DOTTED style lines

		for (int i = 0; i < steps; i++)
		{
			int fillX = (centerX + ((radiusX * fillCos) >> AFP_SHIFT)) >> 1;
			int fillY = (centerY + ((radiusY * fillSin) >> AFP_SHIFT)) >> 1;

			// If this is the exact same pixel as the last one, skip it.
			if (fillX != lastFillX || fillY != lastFillY)
			{
				lastFillX = fillX;
				lastFillY = fillY;

				if ((fillX >= clipX && fillX < clipWidth && fillY >= clipY && fillY < clipHeight) &&
					((strokeStyle == DOTTED && (curPixel & 3) <= 1) || strokeStyle == SOLID))
				{
					if (isOpaque)
					{
						canvasData[(fillY * canvasWidth) + fillX] = color;
					}
					else
					{
						canvasData[(fillY * canvasWidth) + fillX] = pixBlender.blendPixels(color, canvasData[(fillY * canvasWidth) + fillX]);
					}
				}
				curPixel++;
			}

			// As the cos/sin step increments were calculated out of the loop,
			// all we need to do hare are simple multiply-adds on each step.
			int nextCos = (fillCos * stepCos - fillSin * stepSin) >> AFP_SHIFT;
			int nextSin = (fillSin * stepCos + fillCos * stepSin) >> AFP_SHIFT;
			fillCos = nextCos;
			fillSin = nextSin;
		}
	}

	public void drawRect(int x, int y, int width, int height)
	{
		if(width < 0 || height < 0) { return; }
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		width+=1;
		height+=1;
		x += translateX;
		y += translateY;

		final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
		final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
		final int clipWidth = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
		final int clipHeight = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

		final boolean isOpaque = !Mobile.isDoJa && getAlphaComponent() == 255;
		for (int j = 0; j < height; j++)
		{
			for (int i = 0; i < width;)
			{
				// Paint the pixel if the border style is dotted and the current position matches, or if it's plain solid
				if((x+i) >= clipX && (y+j) >= clipY && (x+i) < clipWidth && (y+j) < clipHeight &&
				((strokeStyle == DOTTED && ((j == 0 && (i & 3) <= 1) || (i == 0 && (j & 3) <= 1) ||
				(j == height-1 && (i & 3) <= 1) || (i == width-1 && (j & 3) <= 1)))
				|| strokeStyle == SOLID))
				{
					if(isOpaque) { canvasData[((y + j) * canvasWidth) + (x + i)] = color; }
					else
					{
						canvasData[((y + j) * canvasWidth) + (x + i)] = pixBlender.blendPixels(color, canvasData[((y + j) * canvasWidth) + (x + i)]);
					}
				}

				// We must only draw borders, otherwise this becomes fillRect
				if(j == 0 || j == height-1 || width == 1) { i++; }
				else { i += width-1; }
			}
		}
	}

	public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight)
	{
		if(width < 0 || height < 0) { return; }
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		arcWidth = Math.abs(arcWidth);
		arcHeight = Math.abs(arcHeight);

		// We'll be doing only even arc widths and heights, otherwise the borders will look off (java's Graphics allow odd width/heights though)
		if((arcWidth  & 1) != 0) { arcWidth++; }
		if((arcHeight & 1) != 0) { arcHeight++; }

		if(arcWidth >= width) { arcWidth = width-1; }
		if(arcHeight >= height) { arcHeight = height-1; }

		// Fill the main rectangle area
		drawLine(x + (arcWidth>>1)+1, y, x+width-(arcWidth>>1)-2, y); // Top line
		drawLine(x + (arcWidth>>1)+1, y+height, x+width-(arcWidth>>1)-2, y+height); // Bottom line
		drawLine(x, y+(arcHeight>>1)+1, x, y+height-(arcHeight>>1)-2); // Left line
		drawLine(x+width, y+(arcHeight>>1)+1, x+width, y+height-(arcHeight>>1)-2); // Right line

		// Fill rounded corners
		drawArc(x, y + 1, arcWidth, arcHeight - 1, 90, 90); // Top-left corner
		drawArc(x + width - arcWidth - 1, y + 1, arcWidth, arcHeight - 1, 0, 90); // Top-right corner
		drawArc(x, y + height - arcHeight - 1, arcWidth, arcHeight, 180, 90); // Bottom-left corner
		drawArc(x + width - arcWidth - 1, y + height - arcHeight - 1, arcWidth, arcHeight, 270, 90); // Bottom-right corner
	}

	// Patch: Line break support (May affect other games)
	public void drawString(String str, int x, int y, int anchor)
	{
		if(str == null) { throw new NullPointerException("String cannot be null"); }

		if (anchor != 0)
		{
			int hAlign = anchor & (LEFT | HCENTER | RIGHT);
			int vAlign = anchor & (TOP | BOTTOM | BASELINE | VCENTER);

			// no hAlign flag set? Default to LEFT
			if(hAlign == 0) { hAlign = LEFT; anchor |= LEFT; }
			// no vAlign flag set? Default to TOP
			if(vAlign == 0) { vAlign = TOP; anchor |= TOP; }

			if (hAlign != LEFT && hAlign != HCENTER && hAlign != RIGHT)
			{
				throw new IllegalArgumentException("Invalid horizontal anchor: " + hAlign);
			}
			if (vAlign != TOP && vAlign != BOTTOM && vAlign != BASELINE && !Mobile.compatNightBikeFix)
			{
				throw new IllegalArgumentException("Invalid vertical anchor for text (VCENTER is not allowed): " + vAlign);
			}
			if (anchor != (hAlign | vAlign))
			{
				throw new IllegalArgumentException("Invalid anchor combination:" + anchor + " " + hAlign + " " + vAlign);
			}
		}

		if(str.length() == 0) { return; }

		if(str.indexOf('\n') < 0 && str.indexOf('\r') < 0)
		{
			drawStringSingleLine(str, x, y, anchor);
			return;
		}

		int lineHeight = 0;
		if(Mobile.isDoJa) { lineHeight = dojaFont.getHeight(); }
		else { lineHeight = font.getHeight(); }

		int lineStart = 0;
		int lineIndex = 0;
		for(int i = 0; i <= str.length(); i++)
		{
			boolean end = (i == str.length());
			char ch = end ? 0 : str.charAt(i);
			if(end || ch == '\n' || ch == '\r')
			{
				String line = str.substring(lineStart, i);
				drawStringSingleLine(line, x, y + (lineIndex * lineHeight), anchor);
				lineIndex++;
				if(!end && ch == '\r' && i + 1 < str.length() && str.charAt(i + 1) == '\n') { i++; }
				lineStart = i + 1;
			}
		}
	}

	private void drawStringSingleLine(String str, int x, int y, int anchor)
	{
		if(str != null && str.length() > 0)
		{
			int ascent = 0;
			int height = 0;

			if(Mobile.isDoJa)
			{
				x = AnchorX(x, dojaFont.stringWidth(str), anchor);
				ascent = dojaFont.getAscent();
				height = dojaFont.getHeight();
			}
			else
			{
				x = AnchorX(x, font.stringWidth(str), anchor);
				ascent = font.getBaselinePosition();
				height = font.getHeight();
			}

			y += ascent;

			if((anchor & Graphics.VCENTER)>0) { y = y+(height>>1); }
			if((anchor & Graphics.BOTTOM)>0) { y = y-height; }
			if((anchor & Graphics.BASELINE)>0) { y = y-ascent; }

			gc.drawString(str, x, y);
		}
	}

	public void drawSubstring(String str, int offset, int len, int x, int y, int anchor)
	{
		if (str.length() >= offset + len)
		{
			drawString(str.substring(offset, offset+len), x, y, anchor);
		}
	}

	public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle)
	{
		if (width <= 0 || height <= 0 || arcAngle == 0) { return; }
		if (contextDisposed) throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed");

		x += translateX;
		y += translateY;

		// Arcs are filled by calculating the arc's bounding box, and painting
		// with a standard scanline raster algorithm. We normalize the
		// coordinates (normDx, normDy) so that ovals match Java SE's behavior
		// of angles scaling with the bounding box for any shape.

		// Figure out the start and end points of the bounding box right away,
		// as we can use the clip rectangle as the direct limits for those.
		final int startX = Math.max(x, Math.max(0, getClipX() + translateX));
		final int startY = Math.max(y, Math.max(0, getClipY() + translateY));
		final int endX = Math.min(x + width, Math.min(canvasWidth, getClipX() + translateX + getClipWidth()));
		final int endY = Math.min(y + height, Math.min(canvasHeight, getClipY() + translateY + getClipHeight()));

		// If the resulting angle span doesn't paint any pixels, we can skip
		// this entirely.
		if (startX >= endX || startY >= endY) { return; }

		// SquirrelJME uses Q16.16 as its fixed point scale. Trying to use that
		// here would need many variable promotions to long (invRadius, the
		// normalized coordinates, and more). We use Q16.15 here as that is
		// still precise enough and does not need long promotions.
		final int AFP_SHIFT = 15;
		final int AFP_ONE = 1 << AFP_SHIFT; // 32768
		// Minor error margin for vector cross-product checks, can't be too
		// strict here or we get arcs that are slightly misaligned because
		// the product causes pixels to evaluate as out of bounds. This one
		// results to 64 in Q15.16 and seems to be the best on a wide assortment
		// of angles.
		final int MARGIN = 2 << (AFP_SHIFT - 10);

		final int radiusX = width >> 1;
		final int radiusY = height >> 1;
		final int centerX = x + radiusX;
		final int centerY = y + radiusY;

		// And now the radius reciprocals, for angle normalization (ovals need
		// this for proper shape)
		final int invRadiusX = (AFP_ONE << AFP_SHIFT) / (radiusX > 0 ? radiusX : 1);
		final int invRadiusY = (AFP_ONE << AFP_SHIFT) / (radiusY > 0 ? radiusY : 1);

		// Angle vectors setup. These are what we use to actually check if a
		// pixel is within the angle boundaries for drawing. A full circle
		// actually gives us a fast path where we don't even need to check
		// cross products on each scanline.
		final boolean isFullCircle = Math.abs(arcAngle) >= 360;
		int nStart = (-startAngle) % 360;
		int nEnd = (-startAngle - arcAngle) % 360;
		if (nStart < 0) { nStart += 360; }
		if (nEnd < 0) { nEnd += 360; }

		// We only need to calculate the sine/cosine of the starting and
		// end angles, as we use vector cross-products to check whether the
		// pixel we're going to paint is inside the arc or not (much better
		// performance than doing these per angle step, and also removes the
		// need for atan2() entirely!), while also being easier to read.
		int cosS = 0, cosE = 0, sinS = 0, sinE = 0, crossYStart = 0, crossYEnd = 0, crossStart = 0, crossEnd = 0;
		if (!isFullCircle)
		{
			cosS = fpCos(fastToRadians(nStart)) >> (16 - AFP_SHIFT);
			sinS = fpSin(fastToRadians(nStart)) >> (16 - AFP_SHIFT);
			cosE = fpCos(fastToRadians(nEnd)) >> (16 - AFP_SHIFT);
			sinE = fpSin(fastToRadians(nEnd)) >> (16 - AFP_SHIFT);
		}

		// Arcs may be either convex or concave, thus we need to adapt
		// drawing accordingly. Convex needs pixels to be after the start AND
		// before the end cross-products, while Concave has pixel sweeps going
		// past the arc's boundaries, thus the pixels must be after the start OR
		// before the end cross-products.
		final boolean isConcave = Math.abs(arcAngle) > 180;

		final boolean hasAlpha = getAlphaComponent() < 255;

		for (int py = startY; py < endY; py++)
		{
			int dy = centerY - py;
			int normY = (dy * invRadiusY) >> AFP_SHIFT;
			int normY2 = (normY * normY) >> AFP_SHIFT;

			if (normY2 >= AFP_ONE) { continue; }

			// Find out the arc's boundaries for the current scanline.
			int maxDx = (radiusX * fpSqrt15(AFP_ONE - normY2)) >> AFP_SHIFT;
			int lineStartX = Math.max(startX, centerX - maxDx);
			int lineEndX = Math.min(endX, centerX + maxDx + 1);
			int lineOffset = py * canvasWidth;

			// Pre-scale normDy for 2D cross-product scanline checks in X loop,
			// otherwise we'd waste cycles doing this per-pixel.
			if (!isFullCircle)
			{
				crossYStart = (normY * cosS) >> AFP_SHIFT;
				crossYEnd = (normY * cosE) >> AFP_SHIFT;
			}

			for (int px = lineStartX; px < lineEndX; px++)
			{
				// Not a full circle? Then we need to verify if this pixel
				// is within the arc's boundaries for this scanline.
				if (!isFullCircle)
				{
					int dx = px - centerX;
					int normDx = (dx * invRadiusX) >> AFP_SHIFT;

					if (!isFullCircle)
					{
						crossStart = ((normDx * sinS) >> AFP_SHIFT) + crossYStart;
						crossEnd = ((normDx * sinE) >> AFP_SHIFT) + crossYEnd;
					}

					boolean inSector;
					if (!isConcave)
					{
						// For arcs <= 180 degrees, the pixel must be on the
						// correct side of both boundary rays, otherwise we'll
						// have the whole quadrant drawn at the opposite end...
						if (arcAngle > 0) { inSector = (crossStart >= -MARGIN) && (crossEnd <= MARGIN); }
						else { inSector = (crossStart <= MARGIN) && (crossEnd >= -MARGIN); }
					}
					else
					{
						// For arcs > 180 degrees (concave), similar idea as
						// above when <= 180 degrees.
						if (arcAngle > 0) { inSector = (crossStart >= -MARGIN) || (crossEnd <= MARGIN); }
						else { inSector = (crossStart <= MARGIN) || (crossEnd >= -MARGIN); }
					}

					if (!inSector) { continue; }
				}

				// Then just paint the pixel.
				int idx = lineOffset + px;
				canvasData[idx] = hasAlpha ? pixBlender.blendPixels(color, canvasData[idx]) : color;
			}
		}
	}

	public void fillRect(int x, int y, int width, int height)
	{
		if(width < 0 || height < 0) { return; }
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		x += translateX;
		y += translateY;

		final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
		final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
		final int clipWidth = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
		final int clipHeight = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

		final int icache = (x > clipX) ? 0 : (clipX - x);
		final int jcache = (y > clipY) ? 0 : (clipY - y);

		x += icache;
		y += jcache;
		width -= icache;
		height -= jcache;

		if(y + height > clipHeight) { height = clipHeight - y; }
		if(x + width > clipWidth)   { width = clipWidth - x; }

		/* If width or height ended up as zero, we can exit early */
		if(width <= 0 || height <= 0) { return; }

		boolean isOpaque = !Mobile.isDoJa && getAlphaComponent() == 255;
		int dstRow = y * canvasWidth + x;

		// For opaque, we fill the first row normally, then arraycopy for others
		if (isOpaque)
		{
			int rowEnd = dstRow + width;
			java.util.Arrays.fill(canvasData, dstRow, dstRow + width, color);

			int nextRow = dstRow + canvasWidth;
			for (int j = 1; j < height; j++)
			{
				System.arraycopy(canvasData, dstRow, canvasData, nextRow, width);
				nextRow += canvasWidth;
			}
			return;
		}

		// Alpha requires blending each pixel manually
		for (int j = 0; j < height; j++)
		{
			int dstIdx = dstRow;
			int count = width;

			while (--count >= 0)
			{
				canvasData[dstIdx] = pixBlender.blendPixels(color, canvasData[dstIdx]);
				dstIdx++;
			}

			dstRow += canvasWidth;
		}
	}

	public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		arcWidth = Math.abs(arcWidth);
		arcHeight = Math.abs(arcHeight);
		if(arcWidth == 0 && arcHeight == 0)
		{
			fillRect(x, y, arcWidth, arcHeight);
			return;
		}

		// We'll be doing only even arc widths and heights, otherwise the borders
		// will look off (java's Graphics allow odd width/heights though)
		if((arcWidth  & 1) != 0) { arcWidth++; }
		if((arcHeight & 1) != 0) { arcHeight++; }

		if(arcWidth >= width) { arcWidth = width-1; }
		if(arcHeight >= height) { arcHeight = height-1; }

		// Fill the main rectangle area
		fillRect(x + (arcWidth>>1)+1, y, width - arcWidth - 2, height); // Middle part
		fillRect(x, y + (arcHeight>>1)+1, (arcWidth>>1)+1, height - arcHeight - 2); // Left Side part
		fillRect(x + (width - (arcWidth>>1))-1, y + (arcHeight>>1)+1, (arcWidth>>1)+1, height - arcHeight - 2); // Right Side part

		// Fill rounded corners
		fillArc(x, y, arcWidth, arcHeight, 90, 90); // Top-left corner
		fillArc(x + width - arcWidth - 1, y, arcWidth, arcHeight, 0, 90); // Top-right corner
		fillArc(x, y + height - arcHeight - 1, arcWidth, arcHeight, 180, 90); // Bottom-left corner
		fillArc(x + width - arcWidth - 1, y + height - arcHeight - 1, arcWidth, arcHeight, 270, 90); // Bottom-right corner
	}

	public void setColor(int rgb)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if(!Mobile.isDoJa || (Mobile.isDoJa && Mobile.DoJaVersion < 40))
		{
			setColor((rgb>>16) & 0xFF, (rgb>>8) & 0xFF, rgb & 0xFF);
		}
		else // DoJa 4.0 and above support transparency here
		{
			setAlphaRGB(rgb);
		}
	}

	public void setColor(int r, int g, int b)
	{
		if(r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) { throw new IllegalArgumentException("Invalid color component"); }

		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		color = (0xFF << 24) | (r<<16) | (g<<8) | b; // Alpha is ignored below, we set it just so the color variable is accurate
		gc.setColor(new Color(color));
	}

	// Used by DoJa's Frame.setBackground, to set exclusively the "clearRect"/BG color
	public void setDoJaClearColor(int rgb) { dojaClearColor = rgb; }

	public void setGrayScale(int value) { setColor(value, value, value); }

	public int getGrayScale()
	{
		// calculate this based on a simplified perceived color brightness formula from W3C: https://www.w3.org/TR/AERT/#color-contrast
		return (int) (0.299 * getRedComponent() + 0.587 * getGreenComponent() + 0.114 * getBlueComponent());
	}

	public int getRedComponent() { return (color >> 16) & 0xFF; }

	public int getGreenComponent() { return (color >> 8) & 0xFF; }

	public int getBlueComponent() { return color & 0xFF; }

	public int getColor() { return 0x00FFFFFF & color; }

	public int getDisplayColor(int col) { return 0x00FFFFFF & col; }

	public Font getFont() { return font; }

	public void setStrokeStyle(int stroke)
	{
		if(stroke < SOLID || stroke > DOTTED) { throw new IllegalArgumentException("Invalid stroke style"); }
		if(stroke != strokeStyle) { strokeStyle = stroke; } // We set the stroke when actually drawing in draw* operations
	}

	public int getStrokeStyle() { return strokeStyle;}

	public void setFont(Font font)
	{
		if(font == null) { font = Font.getDefaultFont(); }
		this.font = font;
		gc.setFont(font.awtFont);
	}

	public void setClip(int x, int y, int width, int height)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if(x == clipX && y == clipY && width == clipWidth && height == clipHeight) { return; }
		
		// DoJa's clip is stored untranslated
		if(Mobile.isDoJa)
		{
			x -= getTranslateX();
			y -= getTranslateY();
		}

		gc.setClip(x, y, width, height);
		clipX = x;
		clipY = y;
		clipWidth = width;
		clipHeight = height;

		// Update bound MascotCapsuleV3 renderer's clip as well.
		if(mcv3gc != null) { mcv3gc.syncClip(x, y, width, height); }
	}

	public void clipRect(int x, int y, int width, int height)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if(x == clipX && y == clipY && width == clipWidth && height == clipHeight) { return; }

		gc.clipRect(x, y, width, height);

		final int newX = Math.max(clipX, x);
		final int newY = Math.max(clipY, y);
		clipWidth  = Math.min(clipX + clipWidth,  x + width)  - newX;
		clipHeight = Math.min(clipY + clipHeight, y + height) - newY;
		clipX = newX;
		clipY = newY;

		// Update bound MascotCapsuleV3 renderer's clip as well.
		if(mcv3gc != null) { mcv3gc.syncClip(x, y, width, height); }
	}

	public int getTranslateX() { return translateX; }

	public int getTranslateY() { return translateY; }

	public int getClipHeight() { return clipHeight; }

	public int getClipWidth()  { return clipWidth; }

	public int getClipX()      { return clipX; }

	public int getClipY()      { return clipY; }

	public void translate(int x, int y)
	{
		if(x == 0 && y == 0) { return; }
		
		translateX += x;
		translateY += y;
		clipX -= x;
		clipY -= y;
		gc.translate(x, y);
	}

	private static final int AnchorX(int x, int width, int anchor)
	{
		if (anchor == 0) { return x; }
		int xout = x;
		if ((anchor & HCENTER) != 0) { xout = x - (width >> 1); }
		if ((anchor & RIGHT) != 0)   { xout = x - width; }
		if ((anchor & LEFT) != 0)    { xout = x; }
		return xout;
	}
	
	private static final int AnchorY(int y, int height, int anchor)
	{
		if (anchor == 0) { return y; }
		int yout = y;
		if ((anchor & VCENTER) != 0)  { yout = y - (height >> 1); }
		if ((anchor & TOP) != 0)      { yout = y; }
		if ((anchor & BOTTOM) != 0)   { yout = y - height; }
		if ((anchor & BASELINE) != 0) { yout = y + height; }
		return yout;
	}

	public void setAlphaRGB(int ARGB)
	{
		color = ARGB;
		gc.setColor(new Color(color, true));
	}

	/*
		****************************
			Nokia Direct Graphics
		****************************
	*/
	// http://www.j2megame.org/j2meapi/Nokia_UI_API_1_1/com/nokia/mid/ui/DirectGraphics.html



	public int getNativePixelFormat() { return 0; } // Don't explicitly set any native format for color, let the jar send in whatever it has and we'll convert.

	public int getAlphaComponent() { return (color >> 24 & 0xFF); }

	public void setARGBColor(int argbColor) { setAlphaRGB(argbColor); }

	public void drawImage(javax.microedition.lcdui.Image img, int x, int y, int anchor, int manipulation)
	{
		if(Mobile.compatFantasyZoneFix)
		{
			setClip(getClipX()-getTranslateX(), getClipY()-getTranslateY(), getClipWidth(), getClipHeight());
		}

		// DrawRegion basically handles everything for us at this point
		drawRegion(img, 0, 0, img.getWidth(), img.getHeight(), manipulation, x, y, anchor);

		if(Mobile.compatFantasyZoneFix)
		{
			setClip(getClipX()-getTranslateX(), getClipY()-getTranslateY(), getClipWidth(), getClipHeight());
		}
	}

	public void drawPixels(byte[] pixels, byte[] transparencyMask, int offset, int scanlength, int x, int y, int width, int height, int manipulation, int format)
	{
		if (width < 0 || height < 0) { throw new IllegalArgumentException("drawPixels(byte) received negative width or height"); }
		if (pixels == null) { throw new NullPointerException("drawPixels(byte) received a null pixel array"); }

		int lastRow = offset + (height - 1) * scanlength;
		int reqLen = lastRow + width;
		
		if (offset < 0 || reqLen > pixels.length * nokiaPixPerByte(format)) { throw new ArrayIndexOutOfBoundsException("drawPixels(byte) index out of bounds:" + width + " * " + height + "| pixels len:" + (pixels.length << 3) + "| offset:" + offset); }

		if(width == 0 || height == 0) { return; }

		int c = 0;
		int a = 0xFF;
		final int[] data = new int[width * height];
		int bit;

		switch (format)
		{
			// NOTE on gray scales: The higher the __pixels value on a given
			// position, the darker the pixel. This is so that the output
			// matches actual nokia devices like a 3310, 3410, etc. Which is
			// why (n - c) is used in color scaling. Alpha is scaled normally.
			case DirectGraphics.TYPE_BYTE_1_GRAY_VERTICAL:
				// Bit offset, GRAY_VERTICAL packs 8 vertical pixels in a byte.
				bit = (offset / scanlength) & 7;
				for (int yj = 0; yj < height; yj++)
				{
					int ypos = yj * width;
					int tmp = (((offset / scanlength) + yj) >> 3) *
						scanlength + (offset % scanlength);
					for (int xj = 0; xj < width; xj++)
					{
						// Ignore if accessing out of bounds
						if(tmp + xj >= pixels.length)
							continue;

						c = ((pixels[tmp + xj] >> bit) & 1);

						if (transparencyMask != null)
						{
							a = ((transparencyMask[tmp + xj] >> bit) & 1) * 255;
						}

						c = (1 - c) * 255;

						data[ypos + xj] = (a << 24) | (c << 16) | (c << 8) | c;
					}
					bit++;
					if (bit > 7)
						bit = 0;
				}
				break;

			case DirectGraphics.TYPE_BYTE_1_GRAY:
				bit = 7 - (offset & 7);
				for (int yj = 0; yj < height; yj++)
				{
					int line = offset + yj * scanlength;
					int ypos = yj * width;
					for (int xj = 0; xj < width; xj++)
					{
						if((line + xj) >> 3 >= pixels.length)
							continue;

						c = ((pixels[(line + xj) >> 3] >> bit) & 1);

						if (transparencyMask != null)
						{
							a = ((transparencyMask[(line + xj) >> 3] >> bit) & 1) * 255;
						}

						c = (1 - c) * 255;

						data[ypos + xj] = (a << 24) | (c << 16) | (c << 8) | c;

						bit--;
						if (bit < 0)
							bit = 7;
					}
					bit -= ((scanlength - width) & 7);
					if (bit < 0)
						bit = 8 + bit;
				}
				break;

			/**
			 * Note that the following types were not found in use on any J2ME
			 * apps yet:
			 *
			 * TYPE_BYTE_2_GRAY
			 * TYPE_BYTE_332_RGB
			 * TYPE_BYTE_4_GRAY
			 * TYPE_BYTE_8_GRAY
			 *
			 * On the upside, their packing mode is simpler, being from left
			 * to right and BYTE_2 has 4 pixels in a byte, BYTE_4 has 2 pixels
			 * in a byte, and BYTE_8 + BYTE_332 are one pixel per byte, so no
			 * need for per-bit manipulations.
			 */
			case DirectGraphics.TYPE_BYTE_2_GRAY:
				for (int yj = 0; yj < height; yj++)
				{
					int line = offset + yj * scanlength;
					int ypos = yj * width;

					for (int xj = 0; xj < width; xj++)
					{
						if ((line + (xj >> 2)) >= pixels.length)
							continue;

						c = (pixels[line + xj >> 2] >> (6 - (2 * (xj & 3)))
							& 0x03);
						if (transparencyMask != null)
						{
							a = (transparencyMask[line + xj >> 2] >> (6 -
								(2 * (xj & 3))) & 0x03);

							a *= 85;
						}

						c = (3 - c) * 85;

						data[ypos + xj] = (a << 24) | (c << 16) | (c << 8) | c;
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_332_RGB:
				for (int yj = 0; yj < height; yj++)
				{
					int line = offset + yj * scanlength;
					int ypos = yj * width;

					for (int xj = 0; xj < width; xj++)
					{
						if ((line + xj) >= pixels.length)
							continue;

						/* We have 3 bytes for red and green, 2 for blue */
						c = pixels[line + xj] & 0xFF;
						int r = (c >> 5) & 0x07;
						int g = (c >> 2) & 0x07;
						int b = (c & 0x03);

						/*
						 * Thus we have to expand them to 8 bits for 888_RGB.
						 * This one is a bit more complex than the one for
						 * BYTE_4 and BYTE_8 types, due to 3 bits not mapping
						 * perfectly to the 0x00-0xFF range with a single mul
						 * operation.
						 */
						r = (r * 255) / 7;
						g = (g * 255) / 7;
						b *= 85;

						/*
						 * If a transparencyMask is available, it will have
						 * a full 8 bits of alpha information on each position,
						 * since the transparencyMask's alpha data has to be as
						 * wide as the color/gray data for a given pixel on all
						 * byte types.
						 */
						if (transparencyMask != null)
							a = transparencyMask[line + xj] & 0xFF;

						data[ypos + xj] = (a << 24) | (r << 16) | (g << 8) | b;
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_4_GRAY:
				for (int yj = 0; yj < height; yj++)
				{
					int line = offset + yj * scanlength;
					int ypos = yj * width;

					for (int xj = 0; xj < width; xj++)
					{
						if ((line + (xj >> 1)) >= pixels.length)
							continue;

						c = (pixels[line + xj >> 1] >> (4 * (1 - (xj & 1)))
							& 0x0F);
						if (transparencyMask != null)
						{
							a = (transparencyMask[line + xj >> 1] >> (4 * (1 -
								(xj & 1))) & 0x0F);

							a *= 17;
						}

						c = (15 - c) * 17;

						data[ypos + xj] = (a << 24) | (c << 16) | (c << 8) | c;
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_8_GRAY:
				for (int yj = 0; yj < height; yj++)
				{
					int line = offset + yj * scanlength;
					int ypos = yj * width;

					for (int xj = 0; xj < width; xj++)
					{
						if ((line + xj) >= pixels.length)
							continue;

						c = 255 - (pixels[line + xj] & 0xFF);

						if(transparencyMask != null)
							a = transparencyMask[line + xj] & 0xFF;

						data[ypos + xj] = (a << 24) | (c << 16) | (c << 8) | c;
					}
				}
				break;
			default:
				throw new IllegalArgumentException("Unsupported format: " + format);
		}

		// No transform lets us just do a drawRGB call, which is slightly faster.
		if (manipulation == 0)
		{
		    drawRGB(data, 0, width, x, y, width, height, true);
		    return;
		}
		
		final boolean rotate90 = (manipulation & 0x04) != 0; // 90/270 rotations swap w/h
		drawTransformedImage(data, x, y, rotate90 ? height : width,
			rotate90 ? width  : height,
			0, 0, width, height, mapTransToDoJa(manipulation), width);
	}

	public void drawPixels(int[] pixels, boolean transparency, int offset, int scanlength, int x, int y, int width, int height, int manipulation, int format)
	{
		if (width < 0 || height < 0) { throw new IllegalArgumentException("drawPixels(int) received negative width or height"); }
		if (pixels == null) { throw new NullPointerException("drawPixels(int) received a null pixel array"); }
		
		int lastRow = offset + (height - 1) * scanlength;
		int reqLen = lastRow + width;
		
		if (offset < 0 || reqLen > pixels.length) { throw new ArrayIndexOutOfBoundsException("drawPixels(int) index out of bounds:" + width + " * " + height + "| len:" + pixels.length); }

		if(width == 0 || height == 0) { return; }

		// Fast path: No transform here is pretty much just drawRGB.
		if (manipulation == 0)
		{
		    drawRGB(pixels, offset, scanlength, x, y, width, height, transparency);
		    return;
		}

		// Create the temporary BufferedImage and get its DataBuffer to manipulate it directly.
		int[] data = new int[width * height];
		final int alphaMask = transparency ? 0 : 0xFF000000;

		for (int row = 0; row < height; row++)
		{
			int srcIndex = offset + row * scanlength;
			for (int col = 0; col < width; col++)
			{
				if(srcIndex + col >= pixels.length) { continue; } // Ignore if accessing out of bounds
				data[row * width + col] = pixels[srcIndex + col] | alphaMask;
			}
		}

		final boolean rotate90 = (manipulation & 0x04) != 0; // 90/270 rotations swap w/h
		final int dstW = rotate90 ? height : width;
		final int dstH = rotate90 ? width  : height;
		drawTransformedImage(data, x, y, dstW, dstH, 0, 0, width, height, mapTransToDoJa(manipulation), width);
	}

	public void drawPixels(short[] pixels, boolean transparency, int offset, int scanlength, int x, int y, int width, int height, int manipulation, int format)
	{
		if (width < 0 || height < 0) { throw new IllegalArgumentException("drawPixels(short) received negative width or height"); }
		if (pixels == null) { throw new NullPointerException("drawPixels(short) received a null pixel array"); }
		
		int lastRow = offset + (height - 1) * scanlength;
		int reqLen = lastRow + width;
		
		if (offset < 0 || reqLen > pixels.length) { throw new ArrayIndexOutOfBoundsException("drawPixels(short) index out of bounds:" + width + " * " + height + "| len:" + pixels.length); }

		if(width == 0 || height == 0) { return; }

		int[] data = new int[width * height];
		final int alphaMask = transparency ? 0 : 0xFF000000;
		NokiaPixelSetter setter = getNokiaPixelSetter(format);

		// Prepare the pixel data
		for (int row = 0; row < height; row++)
		{
			int srcIndex = offset + row * scanlength;
			for (int col = 0; col < width; col++)
			{
				if(srcIndex + col >= pixels.length) { continue; } // Ignore if accessing out of bounds
				data[row * width + col] = setter.pixelToColor(pixels[srcIndex + col]) | alphaMask;
			}
		}

		// No transform lets us just do a drawRGB call, which is slightly faster.
		if (manipulation == 0)
		{
		    drawRGB(data, 0, width, x, y, width, height, true);
		    return;
		}

		final boolean rotate90 = (manipulation & 0x04) != 0; // 90/270 rotations swap w/h
		drawTransformedImage(data, x, y, rotate90 ? height : width,
			rotate90 ? width  : height,
			0, 0, width, height, mapTransToDoJa(manipulation), width);
	}

	public void drawPolygon(int[] xPoints, int xOffset, int[] yPoints, int yOffset, int nPoints, int argbColor)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		int temp = color;

		// Drawing a Polygon means basically drawing the edges (lines) between each pair of vertices
		setAlphaRGB(argbColor);
		for(int i=0; i < nPoints; i++)
		{
			if(i == nPoints-1) { drawLine(xPoints[xOffset+i], yPoints[yOffset+i], xPoints[xOffset], yPoints[yOffset]); }
			else { drawLine(xPoints[xOffset+i], yPoints[yOffset+i], xPoints[xOffset+i+1], yPoints[yOffset+i+1]); }
		}
		setAlphaRGB(temp);
	}

	public void drawTriangle(int x1, int y1, int x2, int y2, int x3, int y3)
	{
		drawTriangle(x1, y1, x2, y2, x3, y3, color);
	}

	public void drawTriangle(int x1, int y1, int x2, int y2, int x3, int y3, int argbColor)
	{
		int temp = color;
		setAlphaRGB(argbColor);
		drawLine(x1, y1, x2, y2);
		drawLine(x2, y2, x3, y3);
		drawLine(x3, y3, x1, y1);
		setAlphaRGB(temp);
	}

	public void fillPolygon(int[] xPoints, int xOffset, int[] yPoints, int yOffset, int nPoints, int argbColor)
	{
		if (contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if (nPoints < 3 || ((argbColor >>> 24) == 0)) { return; }

		final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
		final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
		final int clipWidth = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
		final int clipHeight = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

		/*
		 * Filling polygons is done through the canonical Scan Line fill algorithm. It works
		 * just like its description: Find the yMax and yMin of the polygon, calculate the intersections
		 * between each edge, sort intersections by increasing X coordinate, then fill from top to bottom.
		 */
		int ymin = Integer.MAX_VALUE;
		int ymax = Integer.MIN_VALUE;
		for (int i = 0; i < nPoints; i++)
		{
			if (yPoints[i + yOffset] < ymin) { ymin = yPoints[i + yOffset]; }
			if (yPoints[i + yOffset] > ymax) { ymax = yPoints[i + yOffset]; }
		}

		if (ymin + translateY < clipY) { ymin = clipY - translateY; }
		if (ymax + translateY >= clipHeight) { ymax = clipHeight - translateY; }

		if (ymin >= ymax) { return; }

		final boolean isOpaque = ((argbColor >>> 24) == 255);
		int rowOffset = (ymin + translateY) * canvasWidth;

		for (int y = ymin; y < ymax; y++)
		{
			int intersectionCount = 0;
			int j = nPoints - 1;
			
			for (int i = 0; i < nPoints; i++)
			{
				final int yi = yPoints[i + yOffset];
				final int yj = yPoints[j + yOffset];
		
				if ((yi <= y && yj > y) || (yj <= y && yi > y))
				{
					final int xi = xPoints[i + xOffset];
					final int xj = xPoints[j + xOffset];
					final int dy = yj - yi;
					final int rem = (y - yi) * (xj - xi);
		
					final int div;
					if ((rem ^ dy) < 0 && (rem % dy) != 0) { div = (rem - (dy - 1)) / dy; }
					else { div = rem / dy; }
		
					intersections[intersectionCount++] = xi + div + translateX;
				}
				j = i;
			}

			for (int i = 1; i < intersectionCount; i++)
			{
				int key = intersections[i];
				int k = i - 1;
				while (k >= 0 && intersections[k] > key)
				{
					intersections[k + 1] = intersections[k];
					k--;
				}
				intersections[k + 1] = key;
			}

			intersectionCount--; // Drop maxCount by 1, since we check pairs.
			for (int i = 0; i < intersectionCount; i += 2)
			{
				int xStart = intersections[i];
				int xEnd = intersections[i + 1];

				if (xStart < clipX) { xStart = clipX; }
				if (xEnd >= clipWidth) { xEnd = clipWidth - 1; }
				if (xStart > xEnd) { continue; }

				int pixelIdx = rowOffset + xStart;
				if (isOpaque)
				{
					java.util.Arrays.fill(canvasData, pixelIdx, pixelIdx + (xEnd - xStart + 1), argbColor);
				}
				else
				{
					for (int x = xStart; x <= xEnd; x++)
					{
						canvasData[pixelIdx] = pixBlender.blendPixels(argbColor, canvasData[pixelIdx]);
						pixelIdx++;
					}
				}
			}
			rowOffset += canvasWidth;
		}
	}

	public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3)
	{
		fillTriangle(x1, y1, x2, y2, x3, y3, color);
	}

	public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3, int argbColor)
	{
		fillPolygon(new int[]{x1, x2, x3}, 0, new int[] {y1, y2, y3}, 0, 3, argbColor);
	}

	public void getPixels(byte[] pixels, byte[] transparencyMask, int offset, int scanlength, int x, int y, int width, int height, int format)
	{
		if (pixels == null) { throw new NullPointerException("Byte array cannot be null");}

		x += getTranslateX();
		y += getTranslateY();

		if (x < 0|| y < 0 || height < 0 || width < 0)
		{
			throw new IllegalArgumentException("Invalid width,height,x or y");
		}

		int lastRow = offset + (height - 1) * scanlength;
		int reqLen = lastRow + width;
		
		if (offset < 0 || reqLen > pixels.length * nokiaPixPerByte(format))
		{
			throw new ArrayIndexOutOfBoundsException("Requested copy area exceeds bounds of the image");
		}
		
		// Copy only the area that's on screen.
		if(x+width >= canvasWidth) { width = canvasWidth-x; }
		if(y+height >= canvasHeight) { height = canvasHeight-y; }

		switch (format)
		{
			case DirectGraphics.TYPE_BYTE_1_GRAY_VERTICAL:
				for (int row = 0; row < height; row++)
				{
					for (int col = 0; col < width; col++)
					{
						int pixelIndex = (y + row) * canvasWidth + (x + col);
						int pixelValue = canvasData[pixelIndex];

						// Store pixel value as a bit in the pixels array
						int rowOffset = (offset / scanlength) + row;
						int byteIndex = (rowOffset >> 3) * scanlength + (offset % scanlength) + col;
						int bitShift = 7 - (rowOffset & 7);
						
						// Set the bit in the retrieved byte to the expected value.
						pixels[byteIndex] |= ((pixelValue & 0xFF) != 0 ? 1 : 0) << bitShift;
						if(transparencyMask != null) { transparencyMask[byteIndex] |= ((pixelValue & 0xFF000000) != 0 ? 1 : 0) << bitShift; }
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_1_GRAY:
				for (int row = 0; row < height; row++)
				{
					for (int col = 0; col < width; col++)
					{
						int pixelIndex = (y + row) * canvasWidth + (x + col);
						int pixelValue = canvasData[pixelIndex];
						
						int packedIndex = offset + (row * scanlength) + col;
						int byteIndex = packedIndex >> 3;
						int bitIndex = packedIndex & 7;

						pixels[byteIndex] |= ((pixelValue & 0xFF) != 0 ? 1 : 0) << (7 - bitIndex);
						if(transparencyMask != null) { transparencyMask[byteIndex] |= ((pixelValue & 0xFF000000) != 0 ? 1 : 0) << (7 - bitIndex); }
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_2_GRAY:
				for (int row = 0; row < height; row++)
				{
					for (int col = 0; col < width; col++)
					{
						int pixelIndex = (y + row) * canvasWidth + (x + col);
						int pixelValue = canvasData[pixelIndex];

						int byteIndex = (offset + row) * scanlength + (col >> 2);
						int pixelPos = col & 3;

						int grayValue = (pixelValue & 0xFF);
						int c = grayValue / 85;

						pixels[byteIndex] |= c << (6 - (2 * pixelPos));
						if (transparencyMask != null)
						{
							int alphaValue = (pixelValue >> 24) & 0xFF;
							int a = alphaValue / 85;
							transparencyMask[byteIndex] |= a << (6 - (2 * pixelPos));
						}
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_332_RGB:
				for (int row = 0; row < height; row++)
				{
					for (int col = 0; col < width; col++)
					{
						int pixelIndex = (y + row) * canvasWidth + (x + col);
						int pixelValue = canvasData[pixelIndex];

						int byteIndex = (offset + row) * scanlength + col;
						int r = (pixelValue >> 16) & 0xFF;
						int g = (pixelValue >> 8) & 0xFF;
						int b = pixelValue & 0xFF;

						int rgb = ((r * 7 / 255) << 5) | ((g * 7 / 255) << 2) | (b * 3 / 255);

						pixels[byteIndex] = (byte) rgb;
						if (transparencyMask != null)
						{
							int alphaValue = (pixelValue >> 24) & 0xFF;
							transparencyMask[byteIndex] = (byte) alphaValue;
						}
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_4_GRAY:
				for (int row = 0; row < height; row++)
				{
					for (int col = 0; col < width; col++)
					{
						int pixelIndex = (y + row) * canvasWidth + (x + col);
						int pixelValue = canvasData[pixelIndex];

						int byteIndex = (offset + row) * scanlength + (col >> 1);
						int pixelPos = col & 1;

						int grayValue = (pixelValue & 0xFF);
						int c = grayValue / 17;

						pixels[byteIndex] |= c << (4 * (1 - pixelPos));
						if (transparencyMask != null)
						{
							int alphaValue = (pixelValue >> 24) & 0xFF;
							int a = alphaValue / 17;
							transparencyMask[byteIndex] |= a << (4 * (1 - pixelPos));
						}
					}
				}
				break;

			case DirectGraphics.TYPE_BYTE_8_GRAY:
				for (int row = 0; row < height; row++)
				{
					for (int col = 0; col < width; col++)
					{
						int pixelIndex = (y + row) * canvasWidth + (x + col);
						int pixelValue = canvasData[pixelIndex];

						int byteIndex = (offset + row) * scanlength + col;
						int grayValue = (pixelValue & 0xFF);
						pixels[byteIndex] = (byte) grayValue;

						if (transparencyMask != null)
						{
							int alphaValue = (pixelValue >> 24) & 0xFF;
							transparencyMask[byteIndex] = (byte) alphaValue;
						}
					}
				}
				break;
			default:
				throw new IllegalArgumentException("Unsupported format: " + format);
		}
	}

	public void getPixels(int[] pixels, int offset, int scanlength, int x, int y, int width, int height, int format)
	{
		if (pixels == null) { throw new NullPointerException("int array cannot be null"); }

		x += getTranslateX();
		y += getTranslateY();

		if (x < 0|| y < 0 || height < 0 || width < 0)
		{
			throw new IllegalArgumentException("Invalid width,height,x or y");
		}

		if (x < 0 || y < 0 || width * height > pixels.length)
		{
			throw new ArrayIndexOutOfBoundsException("Requested copy area exceeds bounds of the image");
		}

		// Copy only the area that's on screen.
		if(x+width >= canvasWidth) { width = canvasWidth-x; }
		if(y+height >= canvasHeight) { height = canvasHeight-y; }

		for (int row = 0; row < height; row++)
		{
			for(int col = 0; col < width; col++)
			{
				int canvasPixel = canvasData[col + x + (row + y) * canvasWidth];
				int pixelIndex = offset + col + (row * scanlength);
				// getPixels(short[]) explains why blending is done here
				pixels[pixelIndex] = pixBlender.blendPixels(canvasPixel, pixels[pixelIndex]);
			}
		}
	}

	public void getPixels(short[] pixels, int offset, int scanlength, int x, int y, int width, int height, int format)
	{
		if (pixels == null) { throw new NullPointerException("short array cannot be null"); }

		x += getTranslateX();
		y += getTranslateY();

		if (x < 0|| y < 0 || height < 0 || width < 0)
		{
			throw new IllegalArgumentException("Invalid width,height,x or y");
		}

		if (x < 0 || y < 0 || width * height > pixels.length)
		{
			throw new ArrayIndexOutOfBoundsException("Requested copy area exceeds bounds of the image");
		}

		// Copy only the area that's on screen.
		if(x+width >= canvasWidth) { width = canvasWidth-x; }
		if(y+height >= canvasHeight) { height = canvasHeight-y; }

		NokiaPixelSetter setter = getNokiaPixelSetter(format);
		NokiaPixelGetter getter = getNokiaPixelGetter(format);

		for(int row=0; row<height; row++)
		{
			for (int col=0; col<width; col++)
			{
				int canvasPixel = canvasData[col + x + (row + y) * canvasWidth];
				int pixelIndex = offset + col + (row * scanlength);
				// We have to alpha blend this, Lemmings is a game that reuses the same short[] array for drawing terrain here
				// If we just add the canvas pixel directly to it, the transparency will override anything previously in the array pos
				pixels[pixelIndex] = getter.colorToShortPixel(pixBlender.blendPixels(canvasPixel, setter.pixelToColor(pixels[pixelIndex])));
			}
		}
	}

	private int nokiaPixPerByte(int format)
	{
		switch (format)
		{
			case DirectGraphics.TYPE_BYTE_1_GRAY_VERTICAL:
			case DirectGraphics.TYPE_BYTE_1_GRAY:
				return 8;
			case DirectGraphics.TYPE_BYTE_2_GRAY:
				return 4;
			case DirectGraphics.TYPE_BYTE_4_GRAY:
				return 2;
			case DirectGraphics.TYPE_BYTE_332_RGB:
			case DirectGraphics.TYPE_BYTE_8_GRAY:
				return 1;
			default:
				throw new IllegalArgumentException("Unsupported format: " + format);
		}
	}

	/*
		****************************
			Motorola FunLights
		****************************
	*/
	public void drawFunLights(int[] pixelData, int width, int height)
	{
		// Set pixels for the fun lights directly
		for (int y = 0; y < height; y++)
		{
			for (int x = 0; x < width; x++)
			{
				if (x < (width >> 1) && y >= height - (Mobile.funLightRegionSize >> 1)) // Navigation Keypad Region (Bottom-Left)
				{
					if (y < height) pixelData[y * width + x] = Mobile.funLightRegionColor[2]; // funLightColorNav
				}
				else if (x >= (width >> 1) && y >= height - (Mobile.funLightRegionSize >> 1)) // Numeric Keypad Region (Bottom-Right)
				{
					if (y < height) pixelData[y * width + x] = Mobile.funLightRegionColor[3];
				}
				else if (x < (Mobile.funLightRegionSize >> 1) -2) // Left Sideband Region
				{
					pixelData[y * width + x] = Mobile.funLightRegionColor[4];
				}
				else if (x >= width - (Mobile.funLightRegionSize >> 1)) // Right Sideband Region
				{
					pixelData[y * width + x] = Mobile.funLightRegionColor[4];
				}
			}
		}

		// Now apply a Gaussian blur using direct pixel manipulation
		applyGaussianBlur(pixelData, width, height);
	}

	private void applyGaussianBlur(int[] pixels, int width, int height)
	{
		final int[] result = new int[pixels.length];

		final int kernelSize = 7;
		final int kernelRadius = kernelSize >> 1;

		// Horizontal blur
		for (int y = 0; y < height; y++)
		{
			for (int x = 0; x < width; x++)
			{
				if(x > Mobile.funLightRegionSize - kernelRadius && x < width - Mobile.funLightRegionSize + kernelRadius && y < height - Mobile.funLightRegionSize + kernelRadius) { continue; }

				float r = 0, g = 0, b = 0, a = 0;
				float weightSum = 0;

				for (int kx = -kernelRadius; kx <= kernelRadius; kx++)
				{
					int pixelX = x + kx;

					if (pixelX >= 0 && pixelX < width)
					{
						int pixelColor = pixels[y * width + pixelX];
						float kernelWeight = (float) gaussianKernel[kx + kernelRadius] / GAUSSIAN_SCALE_FACTOR;

						r += ((pixelColor >> 16) & 0xff) * kernelWeight;
						g += ((pixelColor >> 8) & 0xff) * kernelWeight;
						b += (pixelColor & 0xff) * kernelWeight;
						a += ((pixelColor >> 24) & 0xff) * kernelWeight;
						weightSum += kernelWeight;
					}
				}

				int newAlpha = (a / weightSum < 255) ? (int)(a / weightSum) : 255;
				int newRed =   (r / weightSum < 255) ? (int)(r / weightSum) : 255;
				int newGreen = (g / weightSum < 255) ? (int)(g / weightSum) : 255;
				int newBlue =  (b / weightSum < 255) ? (int)(b / weightSum) : 255;

				result[y * width + x] = (newAlpha << 24) | (newRed << 16) | (newGreen << 8) | newBlue;
			}
		}

		// vertical blur
		for (int x = 0; x < width; x++)
		{
			for (int y = 0; y < height; y++)
			{
				if(x > Mobile.funLightRegionSize - kernelRadius && x < width - Mobile.funLightRegionSize + kernelRadius && y < height - Mobile.funLightRegionSize + kernelRadius) { continue; }

				float r = 0, g = 0, b = 0, a = 0;
				float weightSum = 0;

				for (int ky = -kernelRadius; ky <= kernelRadius; ky++)
				{
					int pixelY = y + ky;

					if (pixelY >= 0 && pixelY < height)
					{
						int pixelColor = result[pixelY * width + x];
						float kernelWeight = (float) gaussianKernel[ky + kernelRadius] / GAUSSIAN_SCALE_FACTOR;

						r += ((pixelColor >> 16) & 0xff) * kernelWeight;
						g += ((pixelColor >> 8) & 0xff) * kernelWeight;
						b += (pixelColor & 0xff) * kernelWeight;
						a += ((pixelColor >> 24) & 0xff) * kernelWeight;
						weightSum += kernelWeight;
					}
				}

				int newAlpha = (a / weightSum < 255) ? (int)(a / weightSum) : 255;
				int newRed =   (r / weightSum < 255) ? (int)(r / weightSum) : 255;
				int newGreen = (g / weightSum < 255) ? (int)(g / weightSum) : 255;
				int newBlue =  (b / weightSum < 255) ? (int)(b / weightSum) : 255;

				result[y * width + x] = (newAlpha << 24) | (newRed << 16) | (newGreen << 8) | newBlue;
			}
		}
		System.arraycopy(result, 0, pixels, 0, pixels.length);
	}

	/*
		****************************
			DoJa Graphics
		****************************
	*/

	public void dispose()
	{
		contextDisposed = true;
		canvasData = null;
		baseImage = null;
		canvas = null;
		gc.dispose();
	}

	// This has to create a copy of the current graphics context, translation, clip, etc included
	public com.nttdocomo.ui.Graphics copy()
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		com.nttdocomo.ui.Graphics newGc = new com.nttdocomo.ui.Graphics(this.baseImage);

		newGc.translate(getTranslateX(), getTranslateY());
		newGc.setClip(getClipX(), getClipY(), getClipWidth(), getClipHeight());
		newGc.setColor(color);
		newGc.setStrokeStyle(getStrokeStyle());

		return newGc;
	}

	public void copyArea(int x, int y, int width, int height, int dx, int dy)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		// This call uses relative offsets for dx and dy, whereas the one we're
		// offloading to expects absolute offsets, so append the current
		// translation to them.
		copyArea(x, y, width, height, x + dx + getTranslateX(), y + dy + getTranslateY(), 0);
	}

	// Text appears to be rendered with BASELINE anchoring, at least, it's what most DoJa jars seem to like better
	public void drawChars(char[] data, int x, int y, int offset, int length)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if(data == null) { throw new NullPointerException("Null char array received"); }
		if(offset < 0 || length < 0 || offset > data.length || length > data.length - offset) { throw new StringIndexOutOfBoundsException("invalid length and/or position received"); }
		drawChars(data, offset, length, x, y, BASELINE | LEFT);
	}

	public void drawString(String str, int x, int y)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }
		if(str == null) { throw new NullPointerException("Null string received"); }

		if(str.length() > 0) { drawString(str, x, y, BASELINE | LEFT); }
	}

	public void drawImage(com.nttdocomo.ui.Image image, int[] matrix)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		drawImage(image, matrix, 0, 0, image.getWidth(), image.getHeight());
	}

	public void drawImage(com.nttdocomo.ui.Image image, int[] matrix, int sx, int sy, int width, int height)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }
		if (image == null || matrix == null) { throw new NullPointerException("Image or matrix cannot be null"); }
		if (width < 0 || height < 0) { throw new IllegalArgumentException("Width and height must be non-negative"); }
		if (matrix.length < 6) { throw new ArrayIndexOutOfBoundsException("Invalid matrix length"); }

		// Because of course DoJa has a drawing method with AffineTransforms.

		// DoJa is Fixed-point here (everything pre-multiplied by 4096)

		// I'm being conservative here with liberal long usage, maybe we
		// don't need it at all.
		long m00 = matrix[0], m01 = matrix[1];
		long m02 = (matrix[2]) + (translateX << 12); // translateX * 4096.

		long m10 = matrix[3], m11 = matrix[4];
		long m12 = (matrix[5]) + (translateY << 12);

		// Inverse matrix to map the canvas destination pixels (x', y') into
		// the sub-image's local space (x, y). Using the inverse of the
		// determinant here lets us drop divisions entirely, swapping to
		// only mults and a shift back to Q12, both faster than dividing.
		long invDet = (1L << 24) / ((m00 * m11 - m01 * m10) >> 12);
		int inv00 = (int) (( m11 * invDet) >> 12);
		int inv01 = (int) ((-m01 * invDet) >> 12);
		int inv02 = (int) ((((m01 * m12 - m11 * m02) >> 12) * invDet) >> 12);

		int inv10 = (int) ((-m10 * invDet) >> 12);
		int inv11 = (int) (( m00 * invDet) >> 12);
		int inv12 = (int) ((((m10 * m02 - m00 * m12) >> 12) * invDet) >> 12);

		int x0 = (int) (m02 >> 12);
		int y0 = (int) (m12 >> 12);
		int x1 = (int) ((m00 * width + m02) >> 12);
		int y1 = (int) ((m10 * width + m12) >> 12);
		int x2 = (int) ((m01 * height + m02) >> 12);
		int y2 = (int) ((m11 * height + m12) >> 12);
		int x3 = (int) ((m00 * width + m01 * height + m02) >> 12);
		int y3 = (int) ((m10 * width + m11 * height + m12) >> 12);

		int minX = Math.min(Math.min(x0, x1), Math.min(x2, x3));
		int maxX = Math.max(Math.max(x0, x1), Math.max(x2, x3));
		int minY = Math.min(Math.min(y0, y1), Math.min(y2, y3));
		int maxY = Math.max(Math.max(y0, y1), Math.max(y2, y3));

		final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
		final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
		final int clipW = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
		final int clipH = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

		minX = Math.max(minX, clipX);
		maxX = Math.min(maxX, clipW);
		minY = Math.max(minY, clipY);
		maxY = Math.min(maxY, clipH);

		if (minX >= maxX || minY >= maxY) { return; }

		int imgWidth = image.getWidth();
		int imgHeight = image.getHeight();
		int[] imgData = image.getDataBuffer();

		// Compute incremental step vectors across the screen to remove
		// multiplications inside the loop (DDA work from M3G paying off!)
		int stepXx = inv00;
		int stepXy = inv10;

		for (int y = minY; y < maxY; y++)
		{
			int destRow = y * canvasWidth;
			int srcX = inv00 * minX + inv01 * y + inv02;
			int srcY = inv10 * minX + inv11 * y + inv12;

			for (int x = minX; x < maxX; x++)
			{
				// Map screen pixel (x, y) back to sub-image coordinates (fixed-point of course)
				int localX = (srcX >> 12);
				int localY = (srcY >> 12);

				// Don't like those if checks in here, but can't think of a
				// better way to do this right now...
				if (localX >= 0 && localX < width && localY >= 0 && localY < height)
				{
					int imgX = sx + localX;
					int imgY = sy + localY;

					if (imgX >= 0 && imgX < imgWidth && imgY >= 0 && imgY < imgHeight)
					{
						int srcPixel = imgData[imgY * imgWidth + imgX];
						canvasData[destRow + x] = pixBlender.blendPixels(srcPixel, canvasData[destRow + x]);
					}
				}

				srcX += stepXx;
				srcY += stepXy;
			}
		}
	}

	public void drawImage(com.nttdocomo.ui.Image image, int x, int y)
	{
		drawScaledImage(image, x, y, image.getWidth(), image.getHeight(), 0, 0, image.getWidth(), image.getHeight());
	}

	public void drawImage(com.nttdocomo.ui.Image image, int dx, int dy, int sx, int sy, int width, int height)
	{
		width = Math.min(width, image.getWidth());
		height = Math.min(height, image.getHeight());
		drawScaledImage(image, dx, dy, width, height, sx, sy, width, height);
	}

	public void setOrigin(int x, int y)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		translate(x-translateX, y-translateY); // Reset from previous translation
	}

	public void clearClip()
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		setClip(0, 0, canvasWidth, canvasHeight);
	}

	public void setFont(com.nttdocomo.ui.Font dojaFont)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if(dojaFont == null) { dojaFont = com.nttdocomo.ui.Font.getDefaultFont(); }
		this.dojaFont = dojaFont;
		gc.setFont(dojaFont.awtFont);
	}

	// DoJa lock and unlock only matter for Graphics instances that CAN tie
	// into the double-buffering setup (so it must be tied to the back buffer)
	public void lock()
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		if (baseImage == MobilePlatform.getLcdBackbuffer())
		{ 
			// Don't lock immediately if we're in the middle of a post-unlock
			// flush.
			com.nttdocomo.ui.Display.waitForFlush();
			dojaLockCount++;
		}
	}

	public static boolean isDoJaLocked() { return dojaLockCount > 0; }

	public void unlock(boolean forced)
	{
		if (contextDisposed)
		{
			throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed");
		}

		// DoJa says that once this is unlocked, rendering is "reflected on the
		// screen". A distinction is that it doesn't say "immediately", so
		// DoJa Display's refresh thread is what actually presents the buffer
		// in its next refresh. Final Fantasy does need this, DoJa Graphics2 has
		// vblank sync methods that prove that's the expected way to do things,
		// and so far, found no regressions.
		if (baseImage == MobilePlatform.getLcdBackbuffer())
		{
			if (forced) { dojaLockCount = 0; }
			else if (dojaLockCount > 0) { dojaLockCount--; }

			// So we don't update immediately, cool, but what happens when something
			// like Rockman: The Puzzle Battle exists, and after unlocking,
			// immediately locks again to continue drawing? Buffer never gets shown
			// on screen because it's always seen as "locked", thus what we do is
			// to synchronize lock and unlock on the Display refresh code, and once
			// fully unlocked, we flag the buffer for flushing and force lock() to
			// wait for it. That way we still satisfy the spec by not forcing an
			// immediate flush.
			if(!isDoJaLocked()) { com.nttdocomo.ui.Display.flagFlush(); }
		}
	}

	public static int getColorOfRGB(int r, int g, int b)
	{
		return getColorOfRGB(r, g, b, Mobile.DoJaVersion >= 40 ? 255 : 0);
	}

	public static int getColorOfRGB(int r, int g, int b, int a)
	{
		if (a < 0 || a > 255 || r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) { throw new IllegalArgumentException("RGB values must be between 0 and 255"); }

		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	public static int getColorOfName(int name)
	{
		int alpha = Mobile.DoJaVersion >= 40 ? 0xFF000000 : 0x00000000;
		switch (name)
		{
			case BLACK:     return 0x00000000 | alpha; // (0x00, 0x00, 0x00)
			case BLUE:      return 0x000000FF | alpha; // (0x00, 0x00, 0xff)
			case LIME:      return 0x0000FF00 | alpha; // (0x00, 0xff, 0x00)
			case AQUA:      return 0x0000FFFF | alpha; // (0x00, 0xff, 0xff)
			case RED:       return 0x00FF0000 | alpha; // (0xff, 0x00, 0x00)
			case FUCHSIA:   return 0x00FF00FF | alpha; // (0xff, 0x00, 0xff)
			case YELLOW:    return 0x00FFFF00 | alpha; // (0xff, 0xff, 0x00)
			case WHITE:     return 0x00FFFFFF | alpha; // (0xff, 0xff, 0xff)
			case GRAY:      return 0x00808080 | alpha; // (0x80, 0x80, 0x80)
			case NAVY:      return 0x00000080 | alpha; // (0x00, 0x00, 0x80)
			case GREEN:     return 0x00008000 | alpha; // (0x00, 0x80, 0x00)
			case TEAL:      return 0x00008080 | alpha; // (0x00, 0x80, 0x80)
			case MAROON:    return 0x00800000 | alpha; // (0x80, 0x00, 0x00)
			case PURPLE:    return 0x00800080 | alpha; // (0x80, 0x00, 0x80)
			case OLIVE:     return 0x00808000 | alpha; // (0x80, 0x80, 0x00)
			case SILVER:    return 0x00C0C0C0 | alpha; // (0xc0, 0xc0, 0xc0)
			default: throw new IllegalArgumentException("Illegal color name: " + name);
		}
	}

	public void drawPolyline(int[] xPoints, int[] yPoints, int nPoints)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		for (int i = 0; i < nPoints - 1; i++)
		{
			drawLine(xPoints[i], yPoints[i], xPoints[i + 1], yPoints[i + 1]);
		}
	}

	public void drawPolyline(int[] xPoints, int[] yPoints, int offset, int count)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		for (int i = offset; i < offset + count - 1; i++)
		{
			drawLine(xPoints[i], yPoints[i], xPoints[i + 1], yPoints[i + 1]);
		}
	}

	// Those Polygon methods are used by Gang Bullets 2 and Dragon Ball RPG
	public void fillPolygon(final int[] xPoints, final int[] yPoints, final int numPoints)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		fillPolygon(xPoints, 0, yPoints, 0, numPoints, (0xFF << 24) | color);
	}

	public void fillPolygon(final int[] xPoints, final int[] yPoints, final int offset, final int numPoints)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		fillPolygon(xPoints, offset, yPoints, offset, numPoints, (0xFF << 24) | color);
	}

	// Haven't found those in use, but if there's fillPolygon for DoJa, there must be drawPolygon too
	public void drawPolygon(final int[] xPoints, final int[] yPoints, final int numPoints)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		drawPolygon(xPoints, 0, yPoints, 0, numPoints, (0xFF << 24) | color);
	}

	public void drawPolygon(final int[] xPoints, final int[] yPoints, final int offset, final int numPoints)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		drawPolygon(xPoints, offset, yPoints, offset, numPoints, (0xFF << 24) | color);
	}

	public void drawScaledImage(com.nttdocomo.ui.Image image, int dx, int dy, int width, int height, int sx, int sy, int swidth, int sheight)
	{
		if (contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		// DoJa throws exception in this case.
		if (width < 0 || height < 0 || swidth < 0 || sheight < 0) { throw new IllegalArgumentException("Invalid draw area"); }

		// Nothing to draw?
		if (width == 0 || height == 0 || swidth == 0 || sheight == 0) { return; }

		drawTransformedImage(image.getDataBuffer(), dx, dy, width, height, sx, sy, swidth, sheight, this.dojaflipMode, image.getWidth());
	}

	public void drawSpriteSet(com.nttdocomo.ui.SpriteSet sprites)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		Mobile.log(Mobile.LOG_WARNING, PlatformGraphics.class.getName() + ": " + "drawSpriteSet is untested ");

		for (com.nttdocomo.ui.Sprite sprite : sprites.getSprites())  // TODO: Support flip modes
		{
			drawRGB(sprite.getImage().getDataBuffer(), 0, sprite.getImage().getWidth(), sprite.getX(), sprite.getY(), sprite.getImage().getWidth(), sprite.getImage().getHeight(), true);
		}
	}

	public void drawImageMap(com.nttdocomo.ui.ImageMap map, int x, int y)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		Mobile.log(Mobile.LOG_WARNING, PlatformGraphics.class.getName() + ": " + "drawImageMap is untested ");

		map.setWindowLocation(x, y);

		map.draw((com.nttdocomo.ui.Graphics) this);
	}

	public void setFlipMode(int mode)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		switch(mode)
		{
			case FLIP_HORIZONTAL:
			case FLIP_NONE:
			case FLIP_VERTICAL:
			case FLIP_ROTATE:
			case FLIP_ROTATE_LEFT:
			case FLIP_ROTATE_RIGHT:
			case FLIP_ROTATE_RIGHT_HORIZONTAL:
			case FLIP_ROTATE_RIGHT_VERTICAL:
				dojaflipMode = mode;
				break;
			default:
				throw new IllegalArgumentException("Invalid flip mode received: " + mode);
		}
	}

	// These are used in some DoJa versions of Gradius, like Gradius II
	public int getPixel(int x, int y) { return getRGBPixel(x, y); }

	public int getRGBPixel(int x, int y)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }
		return canvasData[y*canvasWidth+x];
	}

	// These aren't documented, but some DoJa jars use them (space Manbow uses setRGBPixel right at the menu for example)
	// They don't seem all too different from lcdui Image's set/getPixel(s) as far as logic goes
	public void setPixel(int x, int y)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		canvasData[y*canvasWidth+x] = color;
	}

	public void setPixel(int x, int y, int color)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }
		int restorecolor = color;
		setAlphaRGB(color);
		setPixel(x, y);
		setAlphaRGB(restorecolor);
	}

	public void setRGBPixel(int x, int y, int color) { setPixel(x, y, color); }

	// Used by Galaga for Mobage, doesn't seem correct yet
	public int[] getPixels(int x, int y, int width, int height, int[] array, int offset)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }
		if(array == null) { throw new NullPointerException("Null data array received"); }
		if(width < 0 || height < 0) { throw new IllegalArgumentException("Invalid value for width or height"); }
		if(offset < 0 || (offset + width*height) > array.length || (offset + width*height) < 0) { throw new ArrayIndexOutOfBoundsException("Requested range is out of bounds"); }

		getPixels(array, offset, width, x, y, width, height, DirectGraphics.TYPE_INT_8888_ARGB);
		return array;
	}

	public void setPixels(int x, int y, int width, int height, int[] array, int offset)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }
		if(array == null) { throw new NullPointerException("Null data array received"); }
		if(width < 0 || height < 0) { throw new IllegalArgumentException("Invalid value for width or height"); }
		if(offset < 0 || (offset + width*height) > array.length || (offset + width*height) < 0) { throw new ArrayIndexOutOfBoundsException("Requested range is out of bounds"); }
		drawRGB(array, offset, width, x, y, width, height, Mobile.DoJaVersion >= 40);
	}

	// Not really found in use yet, but if there's get/setRGBPixel, there should be a get/setRGBPixels too.
	public void setRGBPixels(int x, int y, int width, int height, int[] array, int offset)
	{
		setPixels(x, y, width, height, array, offset);
	}

	public int[] getRGBPixels(int x, int y, int width, int height, int[] array, int offset)
	{
		return getPixels(x, y, width, height, array, offset);
	}

	public void setPictoColorEnabled(boolean b)
	{
		if(contextDisposed) { throw new UIException(UIException.ILLEGAL_STATE, "This graphics context has been disposed"); }

		usePictoColor = b;
	}

	//
	//
	// Other vendors' MascotCapsuleV3 methods (they use the main Graphics method for drawing, not an instance of MCV3's
	// Graphics3D class, or anything similar)
	//
	//

	public void drawCommandList(Texture texture, int x, int y,
		FigureLayout layout, Effect3D effect,
		int[] commandlist)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.drawCommandList(texture, x, y, layout, effect, commandlist);
	}

	public void drawCommandList(Texture[] textures, int x, int y,
		FigureLayout layout, Effect3D effect,
		int[] commandlist)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.drawCommandList(textures, x, y, layout, effect, commandlist);
	}

	// Used by j_phone.amuse.j3d.Canvas3D;
	public void drawFigure(Figure figure, int x, int y)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.drawFigure(figure, x, y, mcv3layout, mcv3effect);
	}
	
	public void drawFigure(Figure figure, int x, int y,
		FigureLayout layout, Effect3D effect)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.drawFigure(figure, x, y, layout, effect);
	}

	// Used by j_phone.amuse.j3d.Canvas3D
	public void setAffineTrans(AffineTrans at)
	{
		if (at == null) { throw new NullPointerException("AffineTrans cannot be null"); }
		
		mcv3layout.setAffineTrans(at);
	}

	public void flush()
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.flush();
	}

	public void renderFigure(Figure figure, int x, int y,
		FigureLayout layout, Effect3D effect)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.renderFigure(figure, x, y, layout, effect);
	}


	public void renderPrimitives(Texture texture, int x, int y,
		FigureLayout layout, Effect3D effect, int command,
		int numPrimitives, int[] vertexCoords, int[] normals, int[] textureCoords, int[] colors)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.renderPrimitives(texture, x, y, layout, effect, command, numPrimitives,
			vertexCoords, normals, textureCoords, colors);
	}

	//
	// DoJa's com.nttdocomo.opt.ui.j3d.Graphics3D classes, as they DO NOT behave like the other
	// vendors, it does have some decent changes from the base MascotCapsuleV3 package.
	//

	public void drawFigure(com.nttdocomo.opt.ui.j3d.Figure figure)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		int prevShading = mcv3effect.getShading();

		Effect3D shading = figure.getTexture() == null ? null : figure.getTexture().getShading();

		// DoJa auto-applies toon shading from the Figure's texture.
		if (shading != null && shading.getShadingType() == Effect3D.TOON_SHADING)
		{
			mcv3effect.setShading(Effect3D.TOON_SHADING);
			mcv3effect.setToonParams(shading.getToonThreshold(), shading.getToonHigh(), shading.getToonLow());
		}

		mcv3gc.drawFigure(figure.getFigure(), 0, 0, mcv3layout, mcv3effect);

		if (shading != null && shading.getShadingType() == Effect3D.TOON_SHADING)
		{
			mcv3effect.setShading(prevShading);
		}
	}

	public void enableLight(boolean b)
	{
		mcv3effect.setLight(b ? mcv3light : null);
	}

	public void enableSemiTransparent(boolean b)
	{
		mcv3effect.setSemiTransparentEnabled(b);
	}

	public void enableSphereMap(boolean b)
	{
		mcv3effect.setSphereTexture(b ? mcv3envMap : null);
	}

	public void enableToonShader(boolean b)
	{
		mcv3effect.setShading(b ? Effect3D.TOON_SHADING : Effect3D.NORMAL_SHADING);
	}

	public void executeCommandList(int[] commandlist)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		// TODO: LocoRoco for SO uses this, seems incorrect.
		mcv3gc.drawCommandList(mcv3textures, 0, 0, mcv3layout, mcv3effect, commandlist);
	}

	public void renderFigure(com.nttdocomo.opt.ui.j3d.Figure figure)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.renderFigure(figure.getFigure(), 0, 0, mcv3layout, mcv3effect);
	}

	public void renderPrimitives(com.nttdocomo.opt.ui.j3d.PrimitiveArray primitives, int command)
	{
		if (primitives == null) { throw new NullPointerException("Primitive array cannot be null"); }

		renderPrimitives(primitives, 0, primitives.size(), command);
	}

	public void renderPrimitives(com.nttdocomo.opt.ui.j3d.PrimitiveArray primitives, int offset, int length, int command)
	{
		if (primitives == null) { throw new NullPointerException("Primitive array cannot be null"); }
		if (offset < 0 || length < 0 || offset + length > primitives.size())
		{
			throw new ArrayIndexOutOfBoundsException("Invalid offset/length");
		}
		if (length == 0) { return; }
			
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		int type = primitives.getType();
		int param = primitives.getParam();
		int pCommand = (command & 0xFF) | (param & 0xFF00) | (type << 24);

		Texture activeTexture = null;
		if (mcv3textures != null && mcv3ActiveTextureIdx >= 0 &&
			mcv3ActiveTextureIdx < mcv3textures.length)
		{
			activeTexture = mcv3textures[mcv3ActiveTextureIdx];
		}

		int[] vertices = primitives.getVertexArray();
		int[] normals = primitives.getNormalArray();
		int[] texCoords = (type == com.nttdocomo.opt.ui.j3d.Graphics3D.PRIMITIVE_POINT_SPRITES)
			? primitives.getPointSpriteArray() : primitives.getTextureCoordArray();
		int[] colors = primitives.getColorArray();

		// MascotME has a method to allow arbitrary offsets rather than
		// hardcoding a 0-offset. Far more efficient than making a bunch of 
		// temp copies here whenever offset > 0.
		mcv3gc.renderPrimitives(activeTexture, 0, 0, mcv3layout, mcv3effect, pCommand,
			offset, length, vertices, normals, texCoords, colors);
	}

	public void setAmbientLight(int intensity)
	{
		mcv3light.setAmbientIntensity(intensity);
	}

	public void setClipRect3D(int x, int y, int width, int height)
	{
		if(mcv3gc == null)
		{
			mcv3gc = new Graphics3D();
			mcv3gc.bind(this);
		}

		mcv3gc.release();

		int tmpx = getClipX();
		int tmpy = getClipY();
		int tmpw = getClipWidth();
		int tmph = getClipHeight();

		setClip(x, y, width, height);

		mcv3gc.bind(this);

		setClip(tmpx, tmpy, tmpw, tmph);
	}

	public void setDirectionLight(com.nttdocomo.opt.ui.j3d.Vector3D direction, int intensity)
	{
		mcv3light.setParallelLightDirection(new Vector3D(direction.x, direction.y, direction.z));
		mcv3light.setParallelLightIntensity(intensity);
	}

	public void setPerspective(int zNear, int zFar, int angle)
	{
		mcv3layout.setPerspective(zNear, zFar, angle);
	}

	public void setPerspective(int zNear, int zFar, int width, int height)
	{
		mcv3layout.setPerspective(zNear, zFar, width, height);
	}

	public void setPrimitiveTexture(int index)
	{
		mcv3ActiveTextureIdx = index;
	}

	public void setPrimitiveTextureArray(com.nttdocomo.opt.ui.j3d.Texture texture)
	{
		mcv3textures = new Texture[]{(Texture) texture};
	}

	public void setPrimitiveTextureArray(com.nttdocomo.opt.ui.j3d.Texture[] textures)
	{
		mcv3textures = new Texture[textures.length];

		for(int i = 0; i < textures.length; i++)
			mcv3textures[i] = (Texture) textures[i];
	}

	public void setScreenCenter(int cx, int cy) { mcv3layout.setCenter(cx, cy); }

	public void setScreenScale(int sx, int sy) { mcv3layout.setScale(sx, sy); }

	public void setScreenView(int width, int height)
	{
		mcv3layout.setParallelSize(width, height);
	}

	public void setSphereTexture(com.nttdocomo.opt.ui.j3d.Texture texture)
	{
		if(texture == null) { throw new NullPointerException("Texture cannot be null"); }
		if(!texture.isForEnv()) { throw new IllegalArgumentException("Texture is for model, not environment."); }
		
		mcv3envMap = (Texture) texture;
	}

	public void setToonParam(int threshold, int high, int low)
	{
		mcv3effect.setToonParams(threshold, high, low);
	}

	public void setViewTrans(com.nttdocomo.opt.ui.j3d.AffineTrans at)
	{
		if (at == null) { throw new NullPointerException("AffineTrans cannot be null"); }
		
		mcv3layout.setAffineTrans(new AffineTrans(
			at.m00, at.m01, at.m02, at.m03,
			at.m10, at.m11, at.m12, at.m13,
			at.m20, at.m21, at.m22, at.m23
		));
	}

	public void setViewTrans(int index) { mcv3layout.selectAffineTrans(index); }

	public void setViewTransArray(com.nttdocomo.opt.ui.j3d.AffineTrans[] ats)
	{
		if (ats == null) { throw new NullPointerException("AffineTrans array cannot be null"); }
		AffineTrans[] viewTrans = new AffineTrans[ats.length];

		for(int i = 0; i < ats.length; i++)
		{
			viewTrans[i] = new AffineTrans(
				ats[i].m00, ats[i].m01, ats[i].m02, ats[i].m03,
				ats[i].m10, ats[i].m11, ats[i].m12, ats[i].m13,
				ats[i].m20, ats[i].m21, ats[i].m22, ats[i].m23);
		}

		mcv3layout.setAffineTrans(viewTrans);
	}

	// Base transformed image drawing method. drawScaledImage, drawRegion and
	// directGraphics' drawImage() use this
	public void drawTransformedImage(int[] imgData, int dx, int dy, int width, int height, int sx, int sy, int swidth, int sheight, int transform, int imgWidth)
	{
		try
		{
			dx += translateX;
			dy += translateY;

			final int clipX = (getClipX() + translateX < 0) ? 0 : (getClipX() + translateX);
			final int clipY = (getClipY() + translateY < 0) ? 0 : (getClipY() + translateY);
			final int clipWidth = (getClipWidth() + getClipX() + translateX > canvasWidth) ? canvasWidth : (getClipWidth() + getClipX() + translateX);
			final int clipHeight = (getClipHeight() + getClipY() + translateY > canvasHeight) ? canvasHeight : (getClipHeight() + getClipY() + translateY);

			int drawX = Math.max(dx, clipX);
			int drawY = Math.max(dy, clipY);
			int drawWidth = Math.min(dx + width, clipWidth);
			int drawHeight = Math.min(dy + height, clipHeight);

			// Area entirely clipped out, skip rendering altogether
			if (drawX >= drawWidth || drawY >= drawHeight) { return; }

			final int imgHeight = imgData.length / imgWidth;
			
			// Some of the following transforms require temp variables
			final int origSwidth = swidth;
			final int origSheight = sheight;

			boolean swapXY = false;
			boolean flipX  = false;
			boolean flipY  = false;

			switch (transform)
			{
				case FLIP_NONE:                    break;
				case FLIP_HORIZONTAL:              flipX = true; break;
				case FLIP_VERTICAL:                flipY = true; break;
				case FLIP_ROTATE:                  flipX = true; flipY = true; break;
				case FLIP_ROTATE_RIGHT:            swapXY = true; flipY = true; break;
				case FLIP_ROTATE_LEFT:             swapXY = true; flipX = true; break;
				case FLIP_ROTATE_RIGHT_VERTICAL:   swapXY = true; flipX = true; flipY = true; break;
				case FLIP_ROTATE_RIGHT_HORIZONTAL: swapXY = true; break;
				default: throw new IllegalArgumentException("Invalid transform");
			}

			if (swapXY)
			{
				int tmp = swidth;
				swidth = sheight;
				sheight = tmp;
			}

			final int xLim = sx + origSwidth - 1;
			final int yLim = sy + origSheight - 1;

			final int stepX = (int) (((long) swidth << 16) / width);
			final int stepY = (int) (((long) sheight << 16) / height);

			int curY = (drawY - dy) * stepY + (stepY >> 1);
			int startX = (drawX - dx) * stepX + (stepX >> 1);

			// Specialize into one for non-swapped X and Y, and another for
			// swapped XY, that way we can extract constant row factors on each
			// mode and skip re-calculating them inside the inner loop. A bit
			// faster overall, especially with -Xint.
			if (!swapXY)
			{
				for (int y = drawY; y < drawHeight; y++)
				{
					int baseY = curY >> 16;
					if (baseY >= sheight) { baseY = sheight - 1; }
					else if (baseY < 0) { baseY = 0; }

					final int srcRow = flipY ? (yLim - baseY) : (sy + baseY);
					final boolean rowInImage = (srcRow >= 0) && (srcRow < imgHeight);
					final int rowOff = srcRow * imgWidth;

					int curX = startX;
					int dIdx = (y * canvasWidth) + drawX;

					for (int x = drawX; x < drawWidth; x++)
					{
						int baseX = curX >> 16;
						if (baseX >= swidth) { baseX = swidth - 1; }
						else if (baseX < 0) { baseX = 0; }

						final int imgX = flipX ? (xLim - baseX) : (sx + baseX);

						if (rowInImage && imgX >= 0 && imgX < imgWidth)
						{
							final int srcPixel = imgData[rowOff + imgX];
							final int alpha = srcPixel >>> 24;

							// SUB and ADD modes always blend.
							if(!(pixBlender instanceof ReplaceBlender) && alpha != 0)
							{
								canvasData[dIdx] = pixBlender.blendPixels(srcPixel, canvasData[dIdx]);
							}
							else if (alpha != 0) // Replace has faster paths.
							{
								if (alpha == 255) { canvasData[dIdx] = srcPixel; }
								else { canvasData[dIdx] = pixBlender.blendPixels(srcPixel, canvasData[dIdx]); }
							}
						}

						dIdx++;
						curX += stepX;
					}

					curY += stepY;
				}
			}
			else
			{
				for (int y = drawY; y < drawHeight; y++)
				{
					int baseY = curY >> 16;
					if (baseY >= sheight) { baseY = sheight - 1; }
					else if (baseY < 0) { baseY = 0; }

					final int rowX = flipX ? (xLim - baseY) : (sx + baseY);

					int curX = startX;
					int dIdx = (y * canvasWidth) + drawX;

					for (int x = drawX; x < drawWidth; x++)
					{
						int baseX = curX >> 16;
						if (baseX >= swidth) { baseX = swidth - 1; }
						else if (baseX < 0) { baseX = 0; }

						final int imgY = flipY ? (yLim - baseX) : (sy + baseX);

						if (((rowX >= 0) && (rowX < imgWidth)) && imgY >= 0 && imgY < imgHeight)
						{
							final int srcPixel = imgData[(imgY * imgWidth) + rowX];
							final int alpha = srcPixel >>> 24;

							if(!(pixBlender instanceof ReplaceBlender) && alpha != 0)
							{
								canvasData[dIdx] = pixBlender.blendPixels(srcPixel, canvasData[dIdx]);
							}
							else if (alpha != 0) // Replace has faster paths.
							{
								if (alpha == 255) { canvasData[dIdx] = srcPixel; }
								else { canvasData[dIdx] = pixBlender.blendPixels(srcPixel, canvasData[dIdx]); }
							}
						}

						dIdx++;
						curX += stepX;
					}

					curY += stepY;
				}
			}
		}
		catch (IllegalArgumentException ie) { throw ie; }
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, PlatformGraphics.class.getName() + ": " + "drawTransformedImage: " + e.getMessage());
			e.printStackTrace();
		}
	}

	private static final int mapTransToDoJa(final int manipulation)
	{
		switch(manipulation)
		{
			case V180:
			case Sprite.TRANS_MIRROR:
			case DirectGraphics.FLIP_HORIZONTAL:
				return FLIP_HORIZONTAL;

			case H180:
			case Sprite.TRANS_MIRROR_ROT180:
			case DirectGraphics.FLIP_VERTICAL:
				return FLIP_VERTICAL;

			case HV270:
			case Sprite.TRANS_ROT270:
			case DirectGraphics.ROTATE_90:
				return FLIP_ROTATE_LEFT;

			case HV:
			case Sprite.TRANS_ROT180:
			case DirectGraphics.ROTATE_180:
				return FLIP_ROTATE;

			case HV90:
			case Sprite.TRANS_ROT90:
			case DirectGraphics.ROTATE_270:
				return FLIP_ROTATE_RIGHT;

			case H90:
			case V270:
			case Sprite.TRANS_MIRROR_ROT90:
				return FLIP_ROTATE_RIGHT_VERTICAL;

			case H270:
			case V90:
			case Sprite.TRANS_MIRROR_ROT270:
				return FLIP_ROTATE_RIGHT_HORIZONTAL;

			case HV180:
			default:
				// This is either already DoJa, or a transform that maps to 0
				return manipulation;
		}
	}

	// FPS COUNTER


	// For now, the logic here works by updating the framerate counter every second
	public synchronized final void showFPS()
	{
		frameCount++;
		if (System.nanoTime() - lastFpsTime >= 1000000000)
		{
			fps = frameCount;
			frameCount = 0;
			lastFpsTime = System.nanoTime();
		}

		String fpsText = "FPS: " + fps;
		int scaledWidth = getFont().stringWidth(fpsText);
		int scaledHeight = getFont().getBaselinePosition();

		if(MobilePlatform.showFPS.equals("TopLeft"))          { setOrigin(2, 2); }
		else if(MobilePlatform.showFPS.equals("TopRight"))    { setOrigin(MobilePlatform.lcdWidth-scaledWidth-2, 2); }
		else if(MobilePlatform.showFPS.equals("BottomLeft"))  { setOrigin(2, MobilePlatform.lcdHeight-scaledHeight-2 - (MobilePlatform.focusCommandBar ? font.getHeight() : 0)); }
		else if(MobilePlatform.showFPS.equals("BottomRight")) { setOrigin(MobilePlatform.lcdWidth-scaledWidth-2, MobilePlatform.lcdHeight-scaledHeight-2 - (MobilePlatform.focusCommandBar ? font.getHeight() : 0)); }

		// Set the overlay background and draw
		setAlphaRGB(0xCCFFFFFF); // BG is a semi-transparent white
		fillRect(0, 0, scaledWidth, scaledHeight);
		// Set the font color and draw it
		setColor(0x000000); // Text color is black
		drawRect(0, 0, scaledWidth, scaledHeight);
		drawString(fpsText, 0, -1, TOP | LEFT);
		setOrigin(0, 0);
	}

	public final void drawFastForwardIndicator()
	{
		try
		{
			int tmpColor = color;
			Font tmpFont = getFont();
			setAlphaRGB(0x90000000);
			gc.fillRect(0, 0, canvasWidth, canvasHeight);
			setFont(HUDFont);
			setColor(0xFFFFAF00);
			int x = (canvasWidth - HUDFont.stringWidth(ffIndicator)) >> 1;
			gc.drawString(ffIndicator, x, HUDFont.getHeight());
			setColor(tmpColor);
			setFont(tmpFont);
		}
		catch (Exception e) { } // We don't care about exceptions here.
	}

	public final void drawPauseIndicator()
	{
		int tmpColor = color;
		Font tmpFont = getFont();
		setAlphaRGB(0x90000000);
		gc.fillRect(0, 0, canvasWidth, canvasHeight);
		setFont(HUDFont);
		setColor(0xFFFFAF00);
		int x = (canvasWidth - HUDFont.stringWidth(pauseIndicator)) >> 1;
		gc.drawString(pauseIndicator, x, HUDFont.getHeight());
		setColor(tmpColor);
		setFont(tmpFont);
	}

	// Helper methods
	protected static final int clamp(int value) { return Math.max(0, Math.min(255, value)); }

	// Square root in fixed point Q16.15 format, specifically for fillArc()
	protected static final int fpSqrt15(int val)
	{
		if (val <= 0) { return 0; }
		int res = 0;

		// Multiply by 2, just so we can shift into Q15 without dropping a fractional
		// part.
		val <<= 1;

		// Start being bit-adjusted for the largest power of 4 value in 32-bit bounds
		int bit = 1 << 30;
		while (bit > val) { bit >>= 2; }

		while (bit != 0)
		{
			if (val >= res + bit)
			{
				val -= res + bit;
				res = (res >> 1) + bit;
			}
			else { res >>= 1; }
			bit >>= 2;
		}
		return res << 7; // Q15 shift adjustment
	}

	// All math here uses a factor of 65536, same as shifting by 16 bits
	protected static final int fastToRadians(int angdeg) { return angdeg * 1144; }

	protected static final int fpCos(int angle) { return (int)(Math.cos(angle * 0.0000152587890625) * 65536); }

	protected static final int fpSin(int angle) { return (int)(Math.sin(angle * 0.0000152587890625) * 65536); }

	// Gets a specific pixel blend mode for use in rendering operations.
	// Doing it this way instead of the prior "blendPixels" method with a
	// switch-case provides a noticeable performance boost, as now we only
	// need to call this ONCE for each draw call, rather than per-pixel.
	protected final PixelBlender getPixelBlender(int blendMode)
	{
		switch (blendMode)
		{
			case com.nttdocomo.opt.ui.Graphics2.OP_REPL:
				return new ReplaceBlender();
			case com.nttdocomo.opt.ui.Graphics2.OP_ADD:
				return new AddBlender();
			case com.nttdocomo.opt.ui.Graphics2.OP_SUB:
				return new SubBlender();
			default:
				return new ReplaceBlender();
		}
	}
	
	// Blending pipelines
	interface PixelBlender { int blendPixels(final int srcPixel, final int destPixel); }

	private final class ReplaceBlender implements PixelBlender
	{
		public int blendPixels(final int srcPixel, final int destPixel)
		{
			final int srcAlpha = (srcPixel >>> 24);
			if (srcAlpha == 0) { return destPixel; }
			if (srcAlpha == 255) { return srcPixel; }

			final int invAlpha = 256 - srcAlpha;
			final int newAlpha = Math.min(255, srcAlpha + (destPixel >>> 24));

			final int blendedRB = ((((srcPixel & 0x00FF00FF) * srcAlpha +
				(destPixel & 0x00FF00FF) * invAlpha) >> 8) & 0x00FF00FF);

			final int blendedG = ((((srcPixel & 0x0000FF00) * srcAlpha +
				(destPixel & 0x0000FF00) * invAlpha) >> 8) & 0x0000FF00);

			return (newAlpha << 24) | blendedRB | blendedG;
		}
	}

	private final class AddBlender implements PixelBlender
	{
		public int blendPixels(final int srcPixel, final int destPixel)
		{
			final int sRatio = srcRatio;
			final int dRatio = dstRatio;

			final int newRed = clamp((((destPixel >> 16) & 0xFF) * dRatio + ((srcPixel >> 16) & 0xFF) * sRatio) >> 8);
			final int newGreen = clamp((((destPixel >> 8) & 0xFF) * dRatio + ((srcPixel >> 8) & 0xFF) * sRatio) >> 8);
			final int newBlue = clamp(((destPixel & 0xFF) * dRatio + (srcPixel & 0xFF) * sRatio) >> 8);
			return 0xFF000000 | (newRed << 16) | (newGreen << 8) | newBlue;
		}
	}

	private final class SubBlender implements PixelBlender
	{
		public int blendPixels(final int srcPixel, final int destPixel)
		{
			final int sRatio = srcRatio;
			final int dRatio = dstRatio;

			final int newRed = clamp((((destPixel >> 16) & 0xFF) * dRatio - ((srcPixel >> 16) & 0xFF) * sRatio) >> 8);
			final int newGreen = clamp((((destPixel >> 8) & 0xFF) * dRatio - ((srcPixel >> 8) & 0xFF) * sRatio) >> 8);
			final int newBlue = clamp(((destPixel & 0xFF) * dRatio - (srcPixel & 0xFF) * sRatio) >> 8);
			return 0xFF000000 | (newRed << 16) | (newGreen << 8) | newBlue;
		}
	}

	// Nokia draw/getPixel pipelines (byte types don't seem like enough of a
	// bottleneck on any platforms that can run FJ2ME+, so they're left out
	// for now)

	public NokiaPixelSetter getNokiaPixelSetter(int format)
	{
		switch (format)
		{
			case DirectGraphics.TYPE_USHORT_1555_ARGB:
				return NokiaPixelSetters.TYPE_USHORT_1555_ARGB;
			case DirectGraphics.TYPE_USHORT_444_RGB:
				return NokiaPixelSetters.TYPE_USHORT_444_RGB;
			case DirectGraphics.TYPE_USHORT_555_RGB:
				return NokiaPixelSetters.TYPE_USHORT_555_RGB;
			case DirectGraphics.TYPE_USHORT_565_RGB:
				return NokiaPixelSetters.TYPE_USHORT_565_RGB;
			/*
			 * Here we cast to USHORT_4444_ARGB if the game just tries sending the pixels with the
			 * "default" short pixel format FreeJ2ME "accepts" (it doesn't expose any of the valid ones
			 * as a way to try and make the game send pixels in their native format. Works for karma studios games.)
			 */
			case 0:
			case DirectGraphics.TYPE_USHORT_4444_ARGB:
				return NokiaPixelSetters.TYPE_USHORT_4444_ARGB;
			default:
				throw new IllegalArgumentException("Unsupported format: " + format);
		}
	}

	public NokiaPixelGetter getNokiaPixelGetter(int format)
	{
		switch (format)
		{
			case DirectGraphics.TYPE_USHORT_1555_ARGB:
				return NokiaPixelGetters.TYPE_USHORT_1555_ARGB;
			case DirectGraphics.TYPE_USHORT_444_RGB:
				return NokiaPixelGetters.TYPE_USHORT_444_RGB;
			case DirectGraphics.TYPE_USHORT_555_RGB:
				return NokiaPixelGetters.TYPE_USHORT_555_RGB;
			case DirectGraphics.TYPE_USHORT_565_RGB:
				return NokiaPixelGetters.TYPE_USHORT_565_RGB;
			/*
			 * Here we cast to USHORT_4444_ARGB if the game just tries sending the pixels with the
			 * "default" short pixel format FreeJ2ME "accepts" (it doesn't expose any of the valid ones
			 * as a way to try and make the game send pixels in their native format. Works for karma studios games.)
			 */
			case 0:
			case DirectGraphics.TYPE_USHORT_4444_ARGB:
				return NokiaPixelGetters.TYPE_USHORT_4444_ARGB;
			default:
				throw new IllegalArgumentException("Unsupported format: " + format);
		}
	}

		
	interface NokiaPixelSetter { int pixelToColor(final short c); }

	interface NokiaPixelGetter { short colorToShortPixel(final int c); }

	static class NokiaPixelSetters
	{
		static final NokiaPixelSetter TYPE_USHORT_1555_ARGB = new NokiaPixelSetter()
		{
			@Override
			public synchronized int pixelToColor(final short c)
			{
				int a = 0xFF, r = 0, g = 0, b = 0;
				a = ((c >> 15) & 0x01) * 0xFF; // just 1 bit for alpha
				r = (c >> 10) & 0x1F;
				g = (c >> 5) & 0x1F;
				b = c & 0x1F;
				r = (r << 3) | (r >> 2);
				g = (g << 3) | (g >> 2);
				b = (b << 3) | (b >> 2);
				return (a << 24) | (r << 16) | (g << 8) | b;
			}
		};

		static final NokiaPixelSetter TYPE_USHORT_444_RGB = new NokiaPixelSetter()
		{
			@Override
			public synchronized int pixelToColor(final short c)
			{
				int a = 0xFF, r = 0, g = 0, b = 0;
				r = (c >> 8) & 0xF;
				g = (c >> 4) & 0xF;
				b = c & 0xF;
				r = (r << 4) | r;
				g = (g << 4) | g;
				b = (b << 4) | b;
				return (a << 24) | (r << 16) | (g << 8) | b;
			}
		};

		static final NokiaPixelSetter TYPE_USHORT_4444_ARGB = new NokiaPixelSetter()
		{
			@Override
			public synchronized int pixelToColor(final short c)
			{
				int a = 0xFF, r = 0, g = 0, b = 0;
				a = (c >> 12) & 0xF;
				r = (c >> 8) & 0xF;
				g = (c >> 4) & 0xF;
				b = c & 0xF;
				a = (a << 4) | a;
				r = (r << 4) | r;
				g = (g << 4) | g;
				b = (b << 4) | b;
				return (a << 24) | (r << 16) | (g << 8) | b;
			}
		};

		static final NokiaPixelSetter TYPE_USHORT_555_RGB = new NokiaPixelSetter()
		{
			@Override
			public synchronized int pixelToColor(final short c)
			{
				int a = 0xFF, r = 0, g = 0, b = 0;
				r = (c >> 10) & 0x1F;
				g = (c >> 5) & 0x1F;
				b = c & 0x1F;
				r = (r << 3) | (r >> 2);
				g = (g << 3) | (g >> 2);
				b = (b << 3) | (b >> 2);
				return (a << 24) | (r << 16) | (g << 8) | b;
			}
		};

		static final NokiaPixelSetter TYPE_USHORT_565_RGB = new NokiaPixelSetter()
		{
			@Override
			public synchronized int pixelToColor(final short c)
			{
				int a = 0xFF, r = 0, g = 0, b = 0;
				r = (c >> 11) & 0x1F;
				g = (c >> 5) & 0x3F;
				b = c & 0x1F;
				r = (r << 3) | (r >> 2);
				g = (g << 2) | (g >> 4);
				b = (b << 3) | (b >> 2);
				return (a << 24) | (r << 16) | (g << 8) | b;
			}
		};
	}

	static class NokiaPixelGetters
	{
		static final NokiaPixelGetter TYPE_USHORT_1555_ARGB = new NokiaPixelGetter()
		{
			@Override
			public synchronized short colorToShortPixel(final int c)
			{
				int a, r, g, b;
				a = (c >>> 31) & 0x1;
				r = (c >> 19) & 0x1F;
				g = (c >> 11) & 0x1F;
				b = (c >> 3) & 0x1F;
				return (short) ((a << 15) | (r << 10) | (g << 5) | b);
			}
		};

		static final NokiaPixelGetter TYPE_USHORT_444_RGB = new NokiaPixelGetter()
		{
			@Override
			public synchronized short colorToShortPixel(final int c)
			{
				int a, r, g, b;
				r = (c >> 20) & 0xF;
				g = (c >> 12) & 0xF;
				b = (c >> 4) & 0xF;
				return (short) ((r << 8) | (g << 4) | b);
			}
		};

		static final NokiaPixelGetter TYPE_USHORT_4444_ARGB = new NokiaPixelGetter()
		{
			@Override
			public synchronized short colorToShortPixel(final int c)
			{
				int a, r, g, b;
				a = (c >>> 28) & 0xF;
				r = (c >> 20) & 0xF;
				g = (c >> 12) & 0xF;
				b = (c >> 4) & 0xF;
				return (short) ((a << 12) | (r << 8) | (g << 4) | b);
			}
		};

		static final NokiaPixelGetter TYPE_USHORT_555_RGB = new NokiaPixelGetter()
		{
			@Override
			public synchronized short colorToShortPixel(final int c)
			{
				int a, r, g, b;
				r = (c >> 19) & 0x1F;
				g = (c >> 11) & 0x1F;
				b = (c >> 3) & 0x1F;
				return (short) ((r << 10) | (g << 5) | b);
			}
		};

		static final NokiaPixelGetter TYPE_USHORT_565_RGB = new NokiaPixelGetter()
		{
			@Override
			public synchronized short colorToShortPixel(final int c)
			{
				int a, r, g, b;
				r = (c >> 19) & 0x1F;
				g = (c >> 10) & 0x3F;
				b = (c >> 3) & 0x1F;
				return (short) ((r << 11) | (g << 5) | b);
			}
		};
	}
}
