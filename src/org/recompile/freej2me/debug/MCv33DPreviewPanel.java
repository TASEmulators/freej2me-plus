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
package org.recompile.freej2me.debug;

import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import com.mascotcapsule.micro3d.v3.AffineTrans;
import com.mascotcapsule.micro3d.v3.Effect3D;
import com.mascotcapsule.micro3d.v3.Figure;
import com.mascotcapsule.micro3d.v3.FigureLayout;
import com.mascotcapsule.micro3d.v3.Light;
import com.mascotcapsule.micro3d.v3.Vector3D;

import org.recompile.mobile.PlatformGraphics;
import org.recompile.mobile.PlatformImage;

public class MCv33DPreviewPanel extends JPanel
{
	private static final int DEFAULT_YAW = 0;
	private static final int DEFAULT_PITCH = 227; // ~20 degrees
	private static final int FULL_TURN = 4096;
	private static final int MAX_PITCH = 1000; // ~88 degrees

	private static final int DEFAULT_CAMERA_DISTANCE = 768;
	private static final int MIN_CAMERA_DISTANCE = 64;
	private static final int MAX_CAMERA_DISTANCE = 8192;

	private static final int DEFAULT_MODEL_SCALE = 256;
	private static final int MIN_MODEL_SCALE = 32;
	private static final int MAX_MODEL_SCALE = 2048;

	private static final int PERSPECTIVE_ANGLE = 768; // ~67 degrees
	private static final int PERSPECTIVE_NEAR = 1;
	private static final int PERSPECTIVE_FAR = 32767;

	// Degrees of rotation per pixel dragged.
	private static final int ORBIT_PER_PIXEL = 4;

	private PlatformImage img;
	private PlatformGraphics gfx;

	private int bgColor = 0x000000;

	private final FigureLayout figureLayout = new FigureLayout();
	private final AffineTrans viewTrans = new AffineTrans();
	private final AffineTrans modelTrans = new AffineTrans();
	private final AffineTrans rotTrans = new AffineTrans();
	private final AffineTrans scaleTrans = new AffineTrans();
	private final Effect3D effect = new Effect3D();
	private final Vector3D lightDir = new Vector3D(-3511, 731, 878);
	private final Light light = new Light(lightDir, 8192, 1755);

	private final Vector3D eyeVec = new Vector3D();
	private final Vector3D lookVec = new Vector3D();
	private final Vector3D targetVec = new Vector3D(0, 0, 0);
	private final Vector3D upVec = new Vector3D(0, 4096, 0);

	private int yaw = DEFAULT_YAW;
	private int pitch = DEFAULT_PITCH;
	private int cameraDistance = DEFAULT_CAMERA_DISTANCE;

	private int lastMouseX = -1, lastMouseY = -1;
	private Figure lastTargetObj = null;

	public MCv33DPreviewPanel()
	{
		setBackground(java.awt.Color.BLACK);
		effect.setLight(light);
		effect.setShading(Effect3D.NORMAL_SHADING);
		initMouse();
		resetCamera();
	}

	public void resetCamera()
	{
		yaw = DEFAULT_YAW;
		pitch = DEFAULT_PITCH;
		cameraDistance = DEFAULT_CAMERA_DISTANCE;
		targetVec.set(0, 0, 0);
		setCamTrans();
		rerenderLast();
	}

	private void rerenderLast()
	{
		if (lastTargetObj != null) { renderObject(lastTargetObj); }
		else { clearBackground(); }
	}

	private void initMouse()
	{
		MouseAdapter adapter = new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				lastMouseX = e.getX();
				lastMouseY = e.getY();
				if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) { resetCamera(); }
			}

			@Override
			public void mouseDragged(MouseEvent e)
			{
				int dx = e.getX() - lastMouseX;
				int dy = e.getY() - lastMouseY;
				lastMouseX = e.getX();
				lastMouseY = e.getY();

				int mods = e.getModifiersEx();
				if ((mods & MouseEvent.BUTTON1_DOWN_MASK) != 0)
				{
					orbitCamera(dx, dy);
					rerenderLast();
				}
				else if ((mods & MouseEvent.BUTTON3_DOWN_MASK) != 0)
				{
					panCamera(dx, dy);
					rerenderLast();
				}
			}

			@Override
			public void mouseWheelMoved(MouseWheelEvent e)
			{
				double zoom = Math.pow(1.12, -e.getPreciseWheelRotation());
				cameraDistance = clamp((int) Math.round(cameraDistance * zoom), MIN_CAMERA_DISTANCE, MAX_CAMERA_DISTANCE);
				setCamTrans();
				rerenderLast();
			}
		};

		addMouseListener(adapter);
		addMouseMotionListener(adapter);
		addMouseWheelListener(adapter);
	}

	private void updateCamera()
	{
		final double yawRad = (yaw / (double) FULL_TURN) * Math.PI * 2.0;
		final double pitchRad = (pitch / (double) FULL_TURN) * Math.PI * 2.0;

		final double cosPitch = Math.cos(pitchRad);
		final double sinPitch = Math.sin(pitchRad);
		final double sinYaw = Math.sin(yawRad);
		final double cosYaw = Math.cos(yawRad);

		final double ox = cameraDistance * cosPitch * sinYaw;
		final double oy = cameraDistance * sinPitch;
		final double oz = cameraDistance * cosPitch * cosYaw;

		eyeVec.set(
			targetVec.x + (int) Math.round(ox),
			targetVec.y + (int) Math.round(oy),
			targetVec.z + (int) Math.round(oz)
		);

		// This must be the viewing direction (eye towards target)
		lookVec.set(targetVec.x - eyeVec.x, targetVec.y - eyeVec.y, targetVec.z - eyeVec.z);
	}

	private void orbitCamera(int dx, int dy)
	{
		yaw = (yaw - dx * ORBIT_PER_PIXEL) & (FULL_TURN - 1);
		pitch = clamp(pitch + dy * ORBIT_PER_PIXEL, -MAX_PITCH, MAX_PITCH);
		setCamTrans();
	}

	private void panCamera(int dx, int dy)
	{
		updateCamera();

		final double fx = lookVec.x, fy = lookVec.y, fz = lookVec.z;
		final double fLen = Math.sqrt(fx * fx + fy * fy + fz * fz);
		if (fLen < 1e-6) { return; }

		final double nx = fx / fLen, ny = fy / fLen, nz = fz / fLen;

		// Same construction as AffineTrans.lookAt().
		double rx = ny * upVec.z - nz * upVec.y;
		double ry = nz * upVec.x - nx * upVec.z;
		double rz = nx * upVec.y - ny * upVec.x;
		final double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
		if (rLen < 1e-6) { return; }
		rx /= rLen; ry /= rLen; rz /= rLen;

		final double camUpX = ry * nz - rz * ny;
		final double camUpY = rz * nx - rx * nz;
		final double camUpZ = rx * ny - ry * nx;

		final double viewHeight = 2.0 * cameraDistance * Math.tan((PERSPECTIVE_ANGLE / (double) FULL_TURN) * Math.PI);
		final double worldPerPixel = viewHeight / Math.max(1, getWidth());

		final double mx = (-dx * rx + dy * camUpX) * worldPerPixel;
		final double my = (-dx * ry + dy * camUpY) * worldPerPixel;
		final double mz = (-dx * rz + dy * camUpZ) * worldPerPixel;

		targetVec.set(
			targetVec.x + (int) Math.round(mx),
			targetVec.y + (int) Math.round(my),
			targetVec.z + (int) Math.round(mz)
		);

		setCamTrans();
	}

	private void setCamTrans()
	{
		updateCamera();

		viewTrans.setIdentity();
		viewTrans.lookAt(eyeVec, lookVec, upVec);
		modelTrans.setIdentity();

		scaleTrans.set(
			DEFAULT_MODEL_SCALE, 0, 0, 0,
			0, DEFAULT_MODEL_SCALE, 0, 0,
			0, 0, DEFAULT_MODEL_SCALE, 0
		);
		modelTrans.mul(scaleTrans);

		viewTrans.mul(modelTrans);
		figureLayout.setAffineTrans(viewTrans);
	}

	public void setPreviewBackground(int bgColor)
	{
		this.bgColor = bgColor;
		rerenderLast();
	}

	private void clearMCv3Target()
	{
		int w = Math.max(1, getWidth());
		int h = Math.max(1, getHeight());

		if (img == null || img.getWidth() != w || img.getHeight() != h)
		{
			img = new PlatformImage(w, h);
			gfx = (PlatformGraphics) img.getMIDPGraphics();
		}

		gfx.setColor(bgColor);
		gfx.fillRect(0, 0, img.getWidth(), img.getHeight());
	}

	public void clearBackground()
	{
		clearMCv3Target();
		repaint();
	}

	public void renderObject(Figure targetObj)
	{
		clearMCv3Target();
		lastTargetObj = targetObj;
		if (targetObj == null)
		{
			repaint();
			return;
		}

		int w = Math.max(1, img.getWidth());
		int h = Math.max(1, img.getHeight());

		figureLayout.setPerspective(PERSPECTIVE_NEAR, PERSPECTIVE_FAR, PERSPECTIVE_ANGLE);
		figureLayout.setCenter(w / 2, h / 2);

		synchronized (gfx)
		{
			try { gfx.drawFigure(targetObj, 0, 0, figureLayout, effect); }
			catch (Exception e) { }
		}

		repaint();
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		if (img == null) { return; }
		g.drawImage(img.getCanvas(), 0, 0, null);
	}

	private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
}
