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

import com.nttdocomo.lang.XString;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformFont;

public class Font extends PlatformFont
{

	public static final int FACE_MONOSPACE = 0x72000000;
	public static final int FACE_PROPORTIONAL = 0x73000000;
	public static final int FACE_SYSTEM = 0x71000000;

	public static final int SIZE_LARGE = 0x70000300;
	public static final int SIZE_MEDIUM = 0x70000200;
	public static final int SIZE_SMALL = 0x70000100;
	public static final int SIZE_TINY = 0x70000400;

	public static final int STYLE_BOLD = 0x70110000;
	public static final int STYLE_BOLDITALIC = 0x70130000;
	public static final int STYLE_ITALIC = 0x70120000;
	public static final int STYLE_PLAIN = 0x70100000;

	public static final int TYPE_DEFAULT = 0x00000000;
	public static final int TYPE_HEADING = 0x00000001;

	private static final int[] supportedSizes = new int[30];

	static
	{
		// Font sizes from 7 to 36 are supported
		for(int i = 0; i < 30; i++) { supportedSizes[i] = i+7; }
	}
	
	// These are used to parse the font type in getFont()
	private static final int BASE = 0x70000000;
	private static final int FACE_MASK  = 0x7F000000;
	private static final int STYLE_MASK = 0x00FF0000;
	private static final int SIZE_MASK  = 0x0000FF00;
	private static final int TYPE_MASK  = 0x000000FF;

	public Font(int face, int style, int size)
	{
		super(face, style, size, false);
	}

	private Font(int face, int style, int size, int dots)
	{
		super(face, style, size, false, dots);
	}

	public int getBBoxHeight(String str) { return getHeight(); }

	public int getBBoxWidth(String str) { return stringWidth(str); }

	public int getBBoxHeight(XString xStr) { return getHeight(); }

	public int getBBoxWidth(XString xStr) { return getBBoxWidth(xStr.getString()); }

	public int getBBoxWidth(XString xStr, int off, int len) { return substringWidth(xStr.toString(), off, len); }

	public static Font getFont(int type)
	{
		final int face  = type & FACE_MASK;
		final int style = type & STYLE_MASK;
		final int size  = type & SIZE_MASK;

		final boolean faceSet = face != 0 && face != BASE;

		if (!faceSet && style == 0 && size == 0)
		{
			if (type == TYPE_DEFAULT) { return getDefaultFont(); }

			if (type == TYPE_HEADING) { return new Font(FACE_SYSTEM, STYLE_BOLD, SIZE_LARGE); }

			throw new IllegalArgumentException("Invalid DoJa font type: " + type);
		}

		if ((faceSet && !validFace(face)) || (style != 0 && !validStyle(style)) ||
		    (size != 0 && !validSize(size)))
		{
			throw new IllegalArgumentException("Invalid DoJa font constant: 0x" + Integer.toHexString(type));
		}

		return new Font(faceSet ? face : FACE_SYSTEM,
			style == 0 ? STYLE_PLAIN : (style | BASE),
			size  == 0 ? SIZE_MEDIUM : (size | BASE));
	}

	public static Font getFont(int type, int fontSize)
	{
		final int face  = type & FACE_MASK;
		final int style = type & STYLE_MASK;
		final boolean faceSet = face != 0 && face != BASE;

		// TYPE_DEFAULT is 0, so it has to be rejected explicitly: the spec says this
		// method does not accept the type-only constants at all. A size inside type is
		// ignored instead of rejected.
		if (type == TYPE_DEFAULT || (type & TYPE_MASK) != 0)
		{
			throw new IllegalArgumentException("TYPE_DEFAULT / TYPE_HEADING are not valid here: 0x" +
				Integer.toHexString(type));
		}
		
		if ((faceSet && !validFace(face)) || (style != 0 && !validStyle(style)))
		{
			throw new IllegalArgumentException("Invalid DoJa font constant: 0x" + Integer.toHexString(type));
		}

		boolean supported = false;
		for (int i = 0; i < supportedSizes.length; i++)
		{
			if (supportedSizes[i] == fontSize) { supported = true; break; }
		}
		if (!supported)
		{
			throw new IllegalArgumentException("Unsupported DoJa font size: " + fontSize + " dots");
		}

		return new Font(faceSet ? face : FACE_SYSTEM,
			style == 0 ? STYLE_PLAIN : (style | BASE), SIZE_MEDIUM, fontSize);
	}

	public static Font getDefaultFont() { return defaultDoJaFont; }

	public static void setDefaultFont(Font font) 
	{
		if(font != null) { defaultDoJaFont = font; }
	}

	public int getLineBreak(XString xStr, int off, int len, int width) { return getLineBreak(xStr.getString(), off, len, width); }

	public int getLineBreak(String str, int off, int len, int width) 
	{
		int currentWidth = 0;
		for (int i = off; i < off + len; i++) 
		{
			currentWidth += stringWidth(str.substring(i, i + 1)); 
			if (currentWidth > width) { return i; }
		}
		return off + len;
	}

	public static int[] getSupportedFontSizes() { return supportedSizes; }

	public int stringWidth(XString xStr) { return stringWidth(xStr.getString()); }
	
	public int stringWidth(XString xStr, int off, int len) { return substringWidth(xStr.getString(), off, len); }

	private static boolean validFace(int field)
	{
		return field == (FACE_SYSTEM & FACE_MASK) || field == (FACE_PROPORTIONAL & FACE_MASK) ||
		       field == (FACE_MONOSPACE & FACE_MASK);
	}

	private static boolean validStyle(int field)
	{
		return field == (STYLE_PLAIN & STYLE_MASK) || field == (STYLE_BOLD & STYLE_MASK) ||
		       field == (STYLE_ITALIC & STYLE_MASK) || field == (STYLE_BOLDITALIC & STYLE_MASK);
	}

	private static boolean validSize(int field)
	{
		return field == (SIZE_TINY & SIZE_MASK) || field == (SIZE_SMALL & SIZE_MASK) ||
		       field == (SIZE_MEDIUM & SIZE_MASK) || field == (SIZE_LARGE & SIZE_MASK);
	}
}
