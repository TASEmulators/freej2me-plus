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
package com.j_phone.amuse.j3d;

import com.mascotcapsule.micro3d.v3.AffineTrans;
import com.mascotcapsule.micro3d.v3.Figure;
import com.mascotcapsule.micro3d.v3.Texture;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformGraphics;

public abstract class Canvas3D extends javax.microedition.lcdui.Canvas
{
	private Texture texture;

	public Canvas3D () { }

	public void setAffineTrans(AffineTrans t) { ((PlatformGraphics)graphics).setAffineTrans(t); }

	public void setScreenScale (int scaleX, int scaleY) { ((PlatformGraphics)graphics).setScreenScale(scaleX, scaleY); }

	public void setScreenCenter (int cx, int cy) { ((PlatformGraphics)graphics).setScreenCenter(cx, cy); }

	public void setTexture (Texture texture)
	{
		if (texture == null) { throw new NullPointerException("Texture cannot be null"); }
		this.texture = texture;
	}

	public void drawFigure(Figure figure)
	{
		if (figure == null) { throw new NullPointerException("Figure cannot be null"); }
		if (texture == null && figure.getNumTextures() == 0) { throw new NullPointerException("Figure has no texture"); }

		// Might not be necessary, but we restore the Figure's previous texture.
		Texture prevTex = figure.getTexture();
		figure.setTexture(texture);
		
		// TODO: This call may be incorrect, but works in Super Puzzle Bobble+.
		((PlatformGraphics)graphics).drawFigure(figure, 0, 0);
		
		if(prevTex != null) { figure.setTexture(prevTex); }
	}

	public void setClipRect(int x, int y, int width, int height)
	{
		if (x < 0 || y < 0 || width < 0 || height < 0 ||
			x + width > getWidth() || y + height > getHeight()) { throw new IllegalArgumentException("Invalid clip region"); }

		// TODO: I wonder if this really is the MCv3 clip...
		((PlatformGraphics)graphics).setClipRect3D(x, y, width, height);
	}
}
