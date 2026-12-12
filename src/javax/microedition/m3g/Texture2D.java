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
package javax.microedition.m3g;

import org.recompile.mobile.Mobile;

public class Texture2D extends Transformable
{

	public static final int FILTER_BASE_LEVEL = 208;
	public static final int FILTER_LINEAR = 209;
	public static final int FILTER_NEAREST = 210;
	public static final int FUNC_ADD = 224;
	public static final int FUNC_BLEND = 225;
	public static final int FUNC_DECAL = 226;
	public static final int FUNC_MODULATE = 227;
	public static final int FUNC_REPLACE = 228;
	public static final int WRAP_CLAMP = 240;
	public static final int WRAP_REPEAT = 241;

	private int blending;
	private int blendColor;
	private int imageFilter;
	private int levelFilter;
	private int wraps;
	private int wrapt;

	Image2D texImage;
	Image2D[] mipmaps;
	float[] mipScales;

	public Texture2D(Image2D image)
	{
		this.wraps = WRAP_REPEAT;
		this.wrapt = WRAP_REPEAT;
		this.levelFilter = FILTER_BASE_LEVEL;
		this.imageFilter = FILTER_NEAREST;
		this.blending = FUNC_MODULATE;
		this.blendColor = 0x00000000;
		this.setImage(image);
	}

	protected Object3D duplicateImpl()
	{
		Texture2D copy = (Texture2D) super.duplicateImpl();
		copy.blending = this.blending;
		copy.blendColor = this.blendColor;
		copy.imageFilter = this.imageFilter;
		copy.levelFilter = this.levelFilter;
		copy.wraps = this.wraps;
		copy.wrapt = this.wrapt;
		copy.setImage(this.texImage); // Already adds the reference

		return copy;
	}

	public int getBlendColor()
	{
		return this.blendColor;
	}

	public int getBlending()
	{
		return this.blending;
	}

	public Image2D getImage()
	{
		return this.texImage;
	}

	public int getImageFilter()
	{
		return this.imageFilter;
	}

	public int getLevelFilter()
	{
		return this.levelFilter;
	}

	public int getWrappingS()
	{
		return this.wraps;
	}

	public int getWrappingT()
	{
		return this.wrapt;
	}

	public void setBlendColor(int RGB)
	{
		this.blendColor = RGB & 0x00FFFFFF; // Make sure alpha is discarded
	}

	public void setBlending(int func)
	{
		if (func != FUNC_REPLACE &&
			func != FUNC_MODULATE &&
			func != FUNC_DECAL &&
			func != FUNC_BLEND &&
			func != FUNC_ADD)
			{ throw new java.lang.IllegalArgumentException("Invalid texture blending mode"); }

		this.blending = func;
	}

	public void setFiltering(int levelFilter, int imageFilter)
	{
		if ((levelFilter != FILTER_BASE_LEVEL &&
			 levelFilter != FILTER_NEAREST &&
			 levelFilter != FILTER_LINEAR) ||
			(imageFilter != FILTER_NEAREST &&
			 imageFilter != FILTER_LINEAR))
			{ throw new java.lang.IllegalArgumentException("Invalid texture filter mode"); }

		this.levelFilter = levelFilter;
		this.imageFilter = imageFilter;
	}

	public void setImage(Image2D image)
	{
		if (image == null)
			{ throw new java.lang.NullPointerException("Cannot set texture as null image."); }
		if (image.getWidth() > Graphics3D.MAX_TEXTURE_DIMENSION ||
			image.getHeight() > Graphics3D.MAX_TEXTURE_DIMENSION)
			{ throw new java.lang.IllegalArgumentException("Invalid texture size"); }

		if (!image.isPOT)
		{
			Mobile.log(Mobile.LOG_WARNING, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "Texture (" + image.getWidth() + "," + image.getHeight() + ") is NPOT! Might cause render issues.");
		}

		removeReference(this.texImage);
		this.texImage = image;
		addReference(this.texImage);

		// Most of the time apps use BASE_LEVEL, so it makes sense to only
		// allocate and track mipmaps if really needed.
		mipmaps = null;
		mipScales = null;
		if (image.isMutable()) { generateMipmaps(); }
	}

	public void setWrapping(int wrapS, int wrapT)
	{
		if ((wrapS != WRAP_CLAMP && wrapS != WRAP_REPEAT) ||
			(wrapT != WRAP_CLAMP && wrapT != WRAP_REPEAT))
			{ throw new java.lang.IllegalArgumentException("Invalid texture wrap mode"); }

		this.wraps = wrapS;
		this.wrapt = wrapT;
	}

	@Override
	void updateProperty(int property, float[] value)
	{
		Mobile.log(Mobile.LOG_DEBUG, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "AnimTrack updating Texture2D property");
		switch (property)
		{
			case AnimationTrack.COLOR:
				int r = Math.max(0, Math.min(255, (int)(value[0] * 255.0f)));
				int g = Math.max(0, Math.min(255, (int)(value[1] * 255.0f)));
				int b = Math.max(0, Math.min(255, (int)(value[2] * 255.0f)));
				this.blendColor = (r << 16) | (g << 8) | b;
				break;
			default:
				super.updateProperty(property, value);
		}
	}

	boolean animTrackCompatible(AnimationTrack track)
	{
		switch (track.getTargetProperty())
		{
			case AnimationTrack.COLOR:
				return true;
			default:
				return super.animTrackCompatible(track);
		}
	}

	// We make some texture coord optimizations in Graphics3D, NPOT
	// breaks them so we must check whether this texture is NPOT.
	final boolean isNPOT() { return !texImage.isPOT; }

	// Generates all mipmaps from the image set to this Texture2D.
	final void generateMipmaps()
	{
		if (mipmaps != null) { return; }
		final int size = Math.max(texImage.width, texImage.height);
		final Image2D[] levels = new Image2D[32 - Integer.numberOfLeadingZeros(size)];
		levels[0] = texImage;
		
		for (int i = 1; i < levels.length; i++) { levels[i] = createDownsampledLevel(levels[i - 1]); }

		// Cache the original width-based scale at each level so we don't need
		// to constantly calculate it on-the-fly.
		mipScales = Graphics3D.INV_MIP_TABLE;
		if (!texImage.isPOT || texImage.width < texImage.height)
		{
			mipScales = new float[levels.length];
			for (int i = 0; i < levels.length; i++)
			{
				final int shift = texImage.widthShift - levels[i].widthShift;
				mipScales[i] = Graphics3D.INV_MIP_TABLE[shift < 0 ? i : shift];
			}
		}
		
		mipmaps = levels;
	}

	// Creates a lower mipmap level of an image using 2x2 box filtering.
	private static final Image2D createDownsampledLevel(Image2D src)
	{
		final int srcW = src.getWidth();
		final int srcH = src.getHeight();
		final int dstW = Math.max(1, srcW >> 1);
		final int dstH = Math.max(1, srcH >> 1);

		// Create target Image2D matching source format
		final Image2D dst = new Image2D(src.getFormat(), dstW, dstH, false);
		final int[] in = src.image, out = dst.image;
		
		final int dx = srcW > 1 ? 1 : 0, dy = srcH > 1 ? srcW : 0;
		final int mask = 0x00FF00FF, rounding = 0x00020002;
		int write = 0;
		
		for (int y = 0; y < dstH; y++)
		{
			int read = (y * 2) * srcW;
			for (int x = 0; x < dstW; x++, read += 2)
			{
				final int c00 = in[read], c10 = in[read + dx];
				final int c01 = in[read + dy], c11 = in[read + dy + dx];
				final int rb = (c00 & mask) + (c10 & mask) + (c01 & mask) + (c11 & mask);
				final int ag = ((c00 >>> 8) & mask) + ((c10 >>> 8) & mask) +
					((c01 >>> 8) & mask) + ((c11 >>> 8) & mask);
					
				out[write++] = (((rb + rounding) >>> 2) & mask) | ((((ag + rounding) >>> 2) & mask) << 8);
			}
		}
		return dst;
	}

	// Returns the image that matches a given LOD level.
	public final Image2D getImageForLOD(int lod)
	{
		if (lod == 0) { return texImage; }
		generateMipmaps();
		return mipmaps[lod >= mipmaps.length ? mipmaps.length - 1 : lod];
	}
}
