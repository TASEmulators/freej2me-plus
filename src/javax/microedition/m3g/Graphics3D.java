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

import java.util.Hashtable;

import javax.microedition.lcdui.Graphics;

import java.util.ArrayList;
import java.util.Arrays;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformGraphics;

public class Graphics3D
{
	/*
	 * Depth buffer clear value: the maximum depth (1.0 in window coordinates)
	 * mapped to the short-based buffer. Depth writes use a 32200 scale
	 * for the depth range mapping but are clamped to 32767 to avoid
	 * overflow when the camera far plane is large (e.g. 80 in
	 * 3dConstructioCombat). Per JSR-184, clear() always resets to max
	 * depth 1.0 regardless of the current depth range.
	 */
	static final short DEPTH_CLEAR_VALUE = (short) 32767;

	// Flag values for FJ2ME+ rendering overrides (bilinear, AA, dithering, etc)
	public static final int MODE_FORCE_DISABLE = 0;
	public static final int MODE_APP_CONTROLLED = 1;
	public static final int MODE_FORCE_ENABLE  = 2;

	// Constants for different span rendering modes, for the specialized span
	// loops.
	private static final int SPAN_GENERAL = 0;
	private static final int SPAN_COLOR = 1;
	private static final int SPAN_NEAREST = 2;
	private static final int SPAN_AFFINE = 3;
	private static final int SPAN_NEAREST_FOG = 4;

	// Pre-computed 1/(1<<N) lookup table for sizes 1 to 2048 in POT. Used by
	// mipmapping.
	static final float[] INV_MIP_TABLE = new float[12];

	// Pre-computed 1/N lookup table for span sizes 1 to 32 in POT, for
	// configurable span sizes in piecewise linear perspective correction.
	static final float[] INV_SPAN_TABLE = new float[33];

	static
	{
		for (int i = 1; i <= 12; i++)
		{
			INV_MIP_TABLE[i-1] = M3GMath.fastReciprocal((float) (1 << (i-1)));
		}

		INV_SPAN_TABLE[0] = 0.0f;
		for (int i = 1; i <= 32; i++)
		{
			INV_SPAN_TABLE[i] = M3GMath.fastReciprocal((float) i);
		}
	}

	public static final int ANTIALIAS = 2;
	public static final int DITHER = 4;
	public static final int OVERWRITE = 16; // This is unused here, as SW rasterization gives us direct control over pixels
	public static final int TRUE_COLOR = 8; // Also unused here, we always render at true color

	public static final boolean SUPPORT_ANTIALIASING = true;
	public static final boolean SUPPORT_TRUE_COLOR = true;
	public static final boolean SUPPORT_DITHERING = true;
	public static final boolean SUPPORT_MIPMAPPING = true;
	public static final boolean SUPPORT_PERSPECTIVE_CORRECTION = true;
	public static final boolean SUPPORT_LOCAL_CAMERA_LIGHTING = true;
	public static final int MAX_LIGHTS = 32;
	public static final int MAX_VIEWPORT_WIDTH = 1024;
	public static final int MAX_VIEWPORT_HEIGHT = 1024;
	public static final int MAX_VIEWPORT_DIMENSION = 1024;
	public static final int MAX_TEXTURE_DIMENSION = 2048;
	public static final int MAX_SPRITE_CROP_DIMENSION = 1024;
	public static final int MAX_TRANSFORMS_PER_VERTEX = 16;
	public static final int NUM_TEXTURE_UNITS = 4;
	private static Hashtable properties;

	// Render target
	private Object target;
	public boolean wireframeDebugFlag = false, untexturedDebugFlag = false, drawHiddenNodesDebugFlag = false, disableCullingDebugFlag = false;
	public boolean forceMipmappingDebugFlag = false;

	private static Graphics3D instance = null;

	// Viewport
	private int viewx;
	private int viewy;
	private int vieww;
	private int viewh;

	/*
	 * Rendering-target state captured by bindTarget. As per JSR-184, viewport
	 * coordinates are relative to the Graphics origin in effect when binding, and
	 * all rendering is clipped against the clip rectangle in effect when binding;
	 * later changes to the bound Graphics must not affect 3D rendering.
	 */
	private int originX, originY;
	private int targetClipX, targetClipY, targetClipW, targetClipH;

	/*
	 * The visible part of the viewport (in viewport-local coordinates): its
	 * intersection with the target clip rectangle. Rendering operations must not
	 * touch pixels outside of it, but clipping to it must not affect projection.
	 */
	private int viewClipL, viewClipT, viewClipR, viewClipB;

	private boolean depthEnabled;
	private short[] depthBuffer;
	// False means the entire physical depth target is still clear, so no
	// need to do it again. clear() is already a rather cheap operation, but
	// i'm running out of ideas to optimize this any further.
	private boolean needsDepthClear;
	private int[] backgroundColumns;
	private int[] halfRows;
	private final float[] spriteVertices = new float[12];
	private float near;
	private float far;

	private int hints;

	private Camera currCam;
	private Transform currCamTrans;
	private Transform currCamTransInv;
	private ArrayList<Light> currLights;
	private ArrayList<Transform> currLightTrans;
	private Transform camTr;

	// Reusable rendering variables
	private int canvasWidth, canvasHeight;
	int[] rasterData;
	final CompositingMode defaultCompositing;
	Graphics3DPipelines.CompositingBlender compBlender;

	// For Edge AA. This one is always assigned offsets in a cross pattern based
	// on the target's width, so that AA sampling is more similar to MSAA's
	// rotated grid sampling. The pattern offset in pixels from the center sample
	// is as follows: [-1,-1], [1, -1], [-1,1], [1,1].
	private final short[] AA_SAMPLE_OFFSETS = new short[4];

	// Texturing
	final Transform texcomptr;
	// Bitmask for texture unit repeat modes.
	// We support 4 units at max, so bits 0..3 = repeatS, bits 4..7 = repeatT,
	// fits in a byte, but integer drops the need for casting.
	static int texRepeatMask;
	final static float[] curS = new float[NUM_TEXTURE_UNITS];
	final static float[] curT = new float[NUM_TEXTURE_UNITS];
	final static float[] stepS = new float[NUM_TEXTURE_UNITS];
	final static float[] stepT = new float[NUM_TEXTURE_UNITS];
	final float[] texScaleBias = new float[4];
	final float[] dsL_dy = new float[NUM_TEXTURE_UNITS];
	final float[] dtL_dy = new float[NUM_TEXTURE_UNITS];
	final float[] sL = new float[NUM_TEXTURE_UNITS];
	final float[] tL = new float[NUM_TEXTURE_UNITS];
	final float[] sBot = new float[NUM_TEXTURE_UNITS];
	final float[] tBot = new float[NUM_TEXTURE_UNITS];
	final float[] sMidL = new float[NUM_TEXTURE_UNITS];
	final float[] tMidL = new float[NUM_TEXTURE_UNITS];
	final float[] sMidR = new float[NUM_TEXTURE_UNITS];
	final float[] tMidR = new float[NUM_TEXTURE_UNITS];
	final float[] sTop = new float[NUM_TEXTURE_UNITS];
	final float[] tTop = new float[NUM_TEXTURE_UNITS];
	final static float[] sStepX = new float[NUM_TEXTURE_UNITS];
	final static float[] sStepY = new float[NUM_TEXTURE_UNITS];
	final static float[] tStepX = new float[NUM_TEXTURE_UNITS];
	final static float[] tStepY = new float[NUM_TEXTURE_UNITS];
	private static final int[] texBlendColors = new int[NUM_TEXTURE_UNITS];
	final static Graphics3DPipelines.TextureBlender[] texBlenders = new Graphics3DPipelines.TextureBlender[NUM_TEXTURE_UNITS];
	final static Graphics3DPipelines.TextureWrapper[] texWrappers = new Graphics3DPipelines.TextureWrapper[NUM_TEXTURE_UNITS];
	final static Graphics3DPipelines.MipmapMode[] mipModes = new Graphics3DPipelines.MipmapMode[NUM_TEXTURE_UNITS];
	final static TextureFilter[] texFilter = new TextureFilter[NUM_TEXTURE_UNITS];
	TexturingMode texMode;

	// Specialize span rendering. That's one of the last few optimizations left
	// to do... and fully occluded spans also get skipped entirely.
	private int spanMode, correctionSpan, rasterThreshold;

	// Flags for configurable render settings, so we don't have to check them
	// for each triangle.
	private boolean rasterDither, rasterHalf, rasterPerspective;
	private boolean rasterDepthTest, rasterDepthWrite, rasterColorWrite;
	private int fogMode, fogRB, fogG;
	private float fogFarNorm, fogDensity, invFogDiv;
	private float zStep, pwStep;

	final float[][] texVerts = new float[NUM_TEXTURE_UNITS][];
	final Transform[] textr = new Transform[NUM_TEXTURE_UNITS];
	static final Texture2D[] textures = new Texture2D[NUM_TEXTURE_UNITS];

	// 3D rendering variables
	static byte ACTIVE_TEXTURE_UNITS;
	final Transform normalMatrix;
	final Transform tr;
	final Transform modelViewTr;
	float[] vertClip = null;
	float[] eyePos = null;
	float[] lightEyePos = null;
	float[] lightEyeDir = null;
	final float[] lightVec = new float[4];
	final float[] coX = new float[3];
	final float[] coZ = new float[3];
	final float[] coW = new float[3];
	float xTop, yTop, zTop;
	float xMidL, yMid, zMidL;
	float xBot, yBot, zBot;
	float xMidR, zMidR;
	float pwTop, pwMidL, pwBot, pwMidR;
	static float dwdx, dwdy;

	float rStepX = 0, gStepX = 0, bStepX = 0, aStepX = 0;
	float rStepY = 0, gStepY = 0, bStepY = 0, aStepY = 0;
	int stepA = 0, stepR = 0, stepG = 0, stepB = 0;

	final float[] scaleBias = new float[4];

	final Transform projectionMatrix = new Transform();
	final int[] renderableTriangles = {0}; // Counter for visible triangles

	// Retained mode temp variables, for layer (and blend) sorted renderOps. We
	// start off with support for up to 64 objects, but grow as needed.

	// [layer, blended?, scope] per op
	private int[] renderIntData = new int[64 * 3];
	// [geom/sprite, triangles, appearance, transform] per op
	private Object[] renderObjData = new Object[64 * 4];
	// Indirect sort index pointer array
	private int[] renderIndices = new int[64];

	/*
	 * Effective alpha factor per queued render op, in 0-256 fixed point, and the
	 * one currently being rasterized. JSR-184: "This can be used to fade groups
	 * of meshes and sprites in and out", and getAlphaFactor() is explicitly the
	 * local factor with "the alpha factors of any ancestors ... not multiplied
	 * in", so the effective value is the product down the scene graph branch.
	 */
	private int[] renderAlphaData = new int[64];
	private float[] renderDistanceData = new float[64];
	private int currAlphaFactor = 256;
	private int renderOpCount = 0;
	private final ArrayList<Transform> nodeTransforms = new ArrayList<Transform>();

	public Graphics3D()
	{
		/*
		 * The default depth range used is that of window coordinates, so 0 to near, and 1 to far
		 * JSR-184 specifies that Normalized Device Coordinates (NDC) can also be used, which ranges from -1 to 1.
		 */
		this.defaultCompositing = new CompositingMode();
		this.near = 0f;
		this.far = 1f;
		this.currCam = null;
		this.currCamTrans = new Transform();
		this.currCamTransInv = new Transform();
		this.currLights = new ArrayList<Light>();
		this.currLightTrans = new ArrayList<Transform>();
		camTr = new Transform();
		tr = new Transform();
		modelViewTr = new Transform();
		normalMatrix = new Transform();
		texcomptr = new Transform();
		for(int i = 0; i < NUM_TEXTURE_UNITS; i++) { textr[i] = new Transform(); }
	}


	public synchronized int addLight(Light light, Transform transform)
	{
		/* As per JSR-184, addLight() must throw a NullPointerException if no light is given */
		if (light == null) { throw new NullPointerException("addLight() was called but no light object was provided."); }

		// We specify a limit, but only because its required,
		// and i really doubt any app will use more than 32
		// lights per mesh. SO even if they do, just accept
		// silently as it doesn't result in such a massive
		// increase to runtime due to when they're calculated.
		this.currLights.add(light);
		this.currLightTrans.add(transform == null ? new Transform() : new Transform(transform));
		return this.currLights.size() - 1;
	}

	public synchronized void bindTarget(Object target)
	{
		/* Calls the method below specifying the depth buffer as enabled, and no render hints, as per JSR-184. */
		this.bindTarget(target, true, 0);
	}

	public synchronized void bindTarget(Object target, boolean depthBuffer, int hints)
	{
		/*
		 * As per JSR-184, this function returns:
		 * NullPointerException: If no render target is received as argument
		 * IllegalStateException: If the current Graphics3D Object already has a render target
		 */
		if (target == null) { throw new NullPointerException("bindTarget() was called but no render target was provided."); }
		if (this.target != null) { throw new IllegalStateException("This Graphics3D object already has a render target."); }
		
		/* The target can be an Image2D Object, or a Graphics Object. */
		if (target instanceof Image2D)
		{
			Image2D i2d = (Image2D) target;

			/* JSR-184 specifies that Image2D render targets can only have RGB or RGBA format. */
			if (i2d.getFormat() != Image2D.RGB && i2d.getFormat() != Image2D.RGBA)
			{ throw new IllegalArgumentException("Received a 2D render target with invalid internal format"); }

			/* It's a 2D image: the origin is its top-left corner, and the clip rectangle
			 * comprises all of its pixels, as per JSR-184. */
			canvasWidth = i2d.getWidth();
			canvasHeight = i2d.getHeight();
			rasterData = i2d.image;
			originX = 0;
			originY = 0;
			targetClipX = 0;
			targetClipY = 0;
			targetClipW = canvasWidth;
			targetClipH = canvasHeight;
			this.viewx = 0;
			this.viewy = 0;
			this.vieww = canvasWidth;
			this.viewh = canvasHeight;
		}
		else if (target instanceof Graphics)
		{
			Graphics pgrp = (Graphics) target;
			// We can get the framebuffer directly from PlatformGraphics for less memory pressure
			rasterData = ((PlatformGraphics) pgrp).getFrameBuffer();
			canvasWidth = pgrp.getCanvas().getWidth();
			canvasHeight = pgrp.getCanvas().getHeight();

			/*
			 * As per JSR-184, the viewport position is relative to the Graphics origin
			 * in effect when calling bindTarget, and rendering is clipped against the
			 * Graphics clip rectangle in effect at that same time. Capture both here.
			 * The clip rectangle is stored in physical target pixels, limited to the
			 * target's bounds.
			 */
			originX = pgrp.getTranslateX();
			originY = pgrp.getTranslateY();
			targetClipX = M3GMath.max(0, pgrp.getClipX() + originX);
			targetClipY = M3GMath.max(0, pgrp.getClipY() + originY);
			targetClipW = M3GMath.min(canvasWidth, pgrp.getClipX() + originX + pgrp.getClipWidth()) - targetClipX;
			targetClipH = M3GMath.min(canvasHeight, pgrp.getClipY() + originY + pgrp.getClipHeight()) - targetClipY;

			/* The default viewport covers the target clip rectangle. */
			this.viewx = targetClipX - originX;
			this.viewy = targetClipY - originY;
			this.vieww = M3GMath.max(1, targetClipW);
			this.viewh = M3GMath.max(1, targetClipH);
		} else
		{
			/* If it is neither of those, throw an IllegalArgumentException as per JSR-184. */
			throw new IllegalArgumentException("Received render target is neither an instance of Image2D nor Graphics");
		}

		/*
		 * The final check performed before binding throws IllegalArgumentException if:
		 * 1 - The render target's width is larger than the max supported.
		 * 2 - The render target's height is taller than the max supported.
		 * 3 - The render hint is an OR bitmask that matches with one or more of [ANTIALIAS, DITHER, TRUE_COLOR, OVERWRITE], or not zero.
		 */
		if (this.vieww > MAX_VIEWPORT_WIDTH || this.viewh > MAX_VIEWPORT_HEIGHT || (hints & ~(ANTIALIAS | DITHER | TRUE_COLOR | OVERWRITE)) != 0)
			{ throw new IllegalArgumentException("Render target either has larger dimensions than supported, or the render hint is invalid"); }

		this.target = target;
		updateViewportClip();

		// This is cheap enough to keep allocated for AA always:
		AA_SAMPLE_OFFSETS[0] = (short) (-canvasWidth - 1); // Top-Left
		AA_SAMPLE_OFFSETS[1] = (short) (-canvasWidth + 1); // Top-Right
		AA_SAMPLE_OFFSETS[2] = (short) (canvasWidth - 1); // Bottom-Left
		AA_SAMPLE_OFFSETS[3] = (short) (canvasWidth + 1); // Bottom-Right

		/*
		 * Depth values belong to physical render-target pixels and are indexed just
		 * like the color buffer. JSR-184 allows the viewport to be freely repositioned
		 * between bind and release (e.g. portal renderers narrowing the viewport per
		 * room), and the depth of a pixel must survive those changes, so the viewport
		 * dimensions must never determine the buffer's size or row stride.
		 */
		if (depthBuffer)
		{
			final int size = canvasWidth * canvasHeight;
			if (this.depthBuffer == null || this.depthBuffer.length < size)
				{ this.depthBuffer = new short[size]; }
			Arrays.fill(this.depthBuffer, 0, size, DEPTH_CLEAR_VALUE);
		}
		needsDepthClear = false;
		this.depthEnabled = depthBuffer;
		this.hints = hints;
	}

	public synchronized void clear(Background background)
	{
		/*
		 * As per JSR-184, this should throw IllegalStateException if this Graphics3D object does not
		 * have a render target. However, some games and demos were written against lenient phone
		 * implementations that treated clear() without a bound target as a silent no-op, and calling
		 * it mid-paint would abort the whole frame here, so just warn and ignore the call instead.
		 */
		if (this.target == null)
		{
			Mobile.log(Mobile.LOG_WARNING, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "clear() called without a render target, ignoring.");
			return;
		}

		final int color = (background != null) ? background.getColor() : 0x00000000;
		final boolean clearColor = (background == null) || background.isColorClearEnabled();
		final boolean clearDepth = (background == null) || background.isDepthClearEnabled();

		// As per JSR-184, clear() affects the visible part of the viewport: fill it
		// with the background color first. The Background crop rectangle is a sampling
		// window into the background image, NOT the destination rectangle. Painting
		// the framebuffer directly keeps this independent from any origin or clip
		// changes made to the bound Graphics after bindTarget.
		final int width = viewClipR - viewClipL, height = viewClipB - viewClipT;

		// Color and depth have the same stride, even on Image2D.
		final int start = (originY + viewy + viewClipT) * canvasWidth + originX + viewx + viewClipL;
		final boolean contiguous = width == canvasWidth;
		final int count = contiguous ? width * height : width;
		final int rows = contiguous ? 1 : height;
		if (clearColor)
		{
			final Image2D bgImg = (background != null) ? background.image : null;
			final boolean imageTarget = target instanceof Image2D;
			if (imageTarget && bgImg != null && bgImg.getFormat() != ((Image2D) target).getFormat())
				{ throw new IllegalArgumentException("The background image to be cleared does not have the same format as the render target."); }
			if (width == 0 || height == 0) { return; }
			final int paintColor = imageTarget ? color : (0xFF000000 | color);
			
			if (bgImg == null || bgImg.image == rasterData)
			{
				for (int i = 0, row = start; i < rows; i++, row += canvasWidth)
					{ Arrays.fill(rasterData, row, row + count, paintColor); }
			}
			if (bgImg != null) { clearToTarget(background, bgImg, paintColor); }
		}

		// bindTarget has already cleared Z, don't repeat that work on the
		// usual render sequence.
		if (clearDepth && needsDepthClear && width > 0 && height > 0)
		{
			for (int i = 0, row = start; i < rows; i++, row += canvasWidth)
				{ Arrays.fill(depthBuffer, row, row + count, DEPTH_CLEAR_VALUE); }
			if (contiguous && height == canvasHeight) { needsDepthClear = false; }
		}
	}

	public synchronized Camera getCamera(Transform transform)
	{
		if (transform != null) { transform.set(this.currCamTrans); }
		return this.currCam;
	}

	public float getDepthRangeFar() { return far; }

	public float getDepthRangeNear() { return near;}

	public int getHints() { return hints; }

	public static synchronized Graphics3D getInstance()
	{
		if(instance == null) { instance = new Graphics3D(); }
		return instance;
	}

	public synchronized Light getLight(int index, Transform transform)
	{
		/* As per JSR-184, throw IndexOutOfBoundsException if the requested light index is out of bounds. */
		if (index < 0 || index > this.currLights.size()) { throw new IndexOutOfBoundsException("The received light index is out of bounds."); }

		/* If a transform variable is received, use it to store the requested light's transform. */
		if (transform != null) { transform.set(this.currLightTrans.get(index)); }

		return this.currLights.get(index);
	}

	/* This is supposed to include nulls, so just return the size */
	public synchronized int getLightCount() { return this.currLights.size(); }

	public synchronized static Hashtable getProperties()
	{
		if (Graphics3D.properties != null)
			return Graphics3D.properties;

		Hashtable<String, Object> p = new Hashtable<String, Object>();
		p.put("supportAntialiasing", SUPPORT_ANTIALIASING);
		p.put("supportTrueColor", SUPPORT_TRUE_COLOR);
		p.put("supportDithering", SUPPORT_DITHERING);
		p.put("supportMipmapping", SUPPORT_MIPMAPPING);
		p.put("supportPerspectiveCorrection", SUPPORT_PERSPECTIVE_CORRECTION);
		p.put("supportLocalCameraLighting", SUPPORT_LOCAL_CAMERA_LIGHTING);
		p.put("maxLights", MAX_LIGHTS);
		p.put("maxViewportWidth", MAX_VIEWPORT_WIDTH);
		p.put("maxViewportHeight", MAX_VIEWPORT_HEIGHT);
		p.put("maxViewportDimension", MAX_VIEWPORT_DIMENSION);
		p.put("maxTextureDimension", MAX_TEXTURE_DIMENSION);
		p.put("maxSpriteCropDimension", MAX_SPRITE_CROP_DIMENSION);
		p.put("maxTransformsPerVertex", MAX_TRANSFORMS_PER_VERTEX);
		p.put("numTextureUnits", NUM_TEXTURE_UNITS);
		Graphics3D.properties = p;

		return Graphics3D.properties;
	}

	public static int getTextureUnitCount() { return NUM_TEXTURE_UNITS; }

	public synchronized Object getTarget() { return this.target; }

	public int getViewportHeight() { return viewh; }

	public int getViewportWidth() { return vieww; }

	public int getViewportX() { return viewx; }

	public int getViewportY() { return viewy; }

	public int getRenderHints() { return this.hints; }

	public boolean isDepthBufferEnabled() { return this.depthEnabled; }

	public synchronized void releaseTarget()
	{
		this.target = null;
		this.rasterData = null;
	}

	public synchronized void render(World world) { render(world, true); }

	// We need this flag in order to properly render Worlds in the M3G Viewer
	public synchronized void render(World world, boolean useWorldCam)
	{
		/* As per JSR-184, throw NullPointerException if the received world is null. */
		if (world == null) { throw new NullPointerException("render(world) was called but no world was provided."); }

		/*
		 * Also per JSR-184, this should throw IllegalStateException when there's no render target
		 * yet. Lenient no-op instead (see the comment in clear() for the rationale).
		 */
		if (this.target == null)
		{
			Mobile.log(Mobile.LOG_WARNING, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "render(world) called without a render target, ignoring.");
			return;
		}

		if(useWorldCam)
		{
			Camera worldCamera = world.getActiveCamera();
	
			if(worldCamera == null) { throw new IllegalStateException("Cannot render a world that has no active camera."); }
	
			camTr.setIdentity();
			if(!worldCamera.getTransformTo(world, camTr)) { throw new IllegalStateException("Active camera is not in world."); }
	
			/* Clear the background first */
			clear(world.getBackground());
	
			setCamera(worldCamera, camTr);
		}
		
		resetLights();
		positionLights(world, world);

		render((Group) world, null);
	}

	public synchronized void render(Node node, Transform transform)
	{
		/* As per JSR-184, throw NullPointerException if no node is received. */
		if(node == null) { throw new NullPointerException("render() was called but no node was provided."); }

		/*
		 * Also per JSR-184, this should throw IllegalStateException when there's no camera or render
		 * target available. Lenient no-op instead (see the comment in clear() for the rationale).
		 */
		if (this.target == null || this.currCam == null)
		{
			Mobile.log(Mobile.LOG_WARNING, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "render(node) called without a camera or render target, ignoring.");
			return;
		}

		/* Also per JSR-184, throw IllegalStateException if if node is not a Sprite3D, Mesh, or Group Object. */
		if (!(node instanceof Mesh || node instanceof Sprite3D || node instanceof Group)) { throw new IllegalArgumentException("Node is not an instance of any of the following: Sprite3D, Mesh, Group"); }

		try
		{
			queueNode(node, transform, 256, 0);
			flushRenderQueue();
		}
		finally
		{
			// Keep the transform scratch buffer and clear everything else...
			for (int i = 0; i < renderOpCount * 4; i += 4)
				{ renderObjData[i] = renderObjData[i + 1] = renderObjData[i + 2] = null; }
			renderOpCount = 0;
		}
	}

	public synchronized void render(VertexBuffer vertices, IndexBuffer triangles, Appearance appearance, Transform transform)
	{ this.render(vertices, triangles, appearance, transform, -1); }

	public synchronized void render(VertexBuffer vertices, IndexBuffer triangles, Appearance appearance, Transform transform, int scope)
	{ renderSubmesh(vertices, triangles, appearance, transform, scope, 256); }

	private static void transformVertices(Transform transform, VertexArray src, float[] dst, boolean texture)
	{
		final int dims = src.getComponentCount();
		final int end = src.getVertexCount() * dims;
		final int stride = texture ? 2 : 4;
		final float[] m = transform.matrix;
		final byte[] bytes = src.vertArrayByteSize;
		final short[] shorts = src.vertArrayShortSize;
		for (int i = 0, j = 0; i < end; i += dims, j += stride)
		{
			final float x, y, z;
			if (bytes != null)
			{
				x = bytes[i]; y = bytes[i + 1]; z = dims == 3 ? bytes[i + 2] : 0;
			}
			else
			{
				x = shorts[i]; y = shorts[i + 1]; z = dims == 3 ? shorts[i + 2] : 0;
			}
			dst[j]     = m[0] * x + m[1] * y + m[2] * z + m[3];
			dst[j + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
			if (!texture)
			{
				dst[j + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
				dst[j + 3] = m[12] * x + m[13] * y + m[14] * z + m[15];
			}
		}
	}

	// Called only from synchronized render entry points, like renderTriangleHalf.
	private void renderSubmesh(VertexBuffer vertices, IndexBuffer triangles, Appearance appearance, Transform transform, int scope, int alphaFactor)
	{
		this.currAlphaFactor = alphaFactor;

		/* As per JSR-184, if vertices, triangles or appearence are null, throw a NullPointerException. */
		if (vertices == null || triangles == null || appearance == null) { throw new NullPointerException("Tried to render a submesh with incomplete info."); }

		/*
		 * Also per JSR-184, this should throw IllegalStateException if the application tries to render
		 * without having set up a render target or camera beforehand. Lenient no-op instead (see the
		 * comment in clear() for the rationale).
		 */
		if (this.target == null || this.currCam == null)
		{
			Mobile.log(Mobile.LOG_WARNING, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "render(submesh) called without a camera or render target, ignoring.");
			return;
		}

		/*
		 * JSR-184 scope culling: geometry is only rendered if its scope intersects the
		 * camera's scope. Games hide nodes by calling setScope(0) on them (e.g. pooled
		 * objects parked inside a Group), so ignoring this draws them all at the origin.
		 */
		if ((scope & this.currCam.getScope()) == 0) { return; }
		final boolean wireframe = Mobile.M3GRenderWireframe || this.wireframeDebugFlag;
		if (!wireframe && (viewClipL == viewClipR || viewClipT == viewClipB)) { return; }

		final int projType = this.currCam.getProjection(projectionMatrix);

		final CompositingMode compositingMode = appearance.getCompositingMode() != null ? appearance.getCompositingMode() : this.defaultCompositing;
		compBlender = getCompositingBlender(compositingMode.getBlending());
		final Material material = appearance.getMaterial();
		final PolygonMode pmode = appearance.getPolygonMode();
		final int shadingMode = (pmode != null) ? pmode.getShading() : PolygonMode.SHADE_SMOOTH;
		int cullingMode = (pmode != null) ? pmode.getCulling() : PolygonMode.CULL_BACK;
		final int windingOrder = (pmode != null) ? pmode.getWinding() : PolygonMode.WINDING_CCW;
		final boolean twoSidedLighting = (pmode != null) && pmode.isTwoSidedLightingEnabled();
		final boolean localCameraLight = (pmode != null) && pmode.isLocalCameraLightingEnabled();
		// these ones can be overridden by FJ2ME+
		boolean doAntiAlias = (Mobile.m3gAntiAliasingMode == MODE_FORCE_ENABLE)
			|| (Mobile.m3gAntiAliasingMode == MODE_APP_CONTROLLED && (this.hints & ANTIALIAS) != 0);
		boolean perspectiveCorrection = (pmode != null) && pmode.isPerspectiveCorrectionEnabled();

		// Set up fog properties
		final Fog fog = Mobile.m3gDisableFog ? null : appearance.getFog();

		perspectiveCorrection = fog != null || (perspectiveCorrection && (projType != Camera.PARALLEL)); // fog usage enables it
		perspectiveCorrection = (Mobile.m3gPerspectiveCorrectionMode == MODE_FORCE_ENABLE)
			|| (Mobile.m3gPerspectiveCorrectionMode == MODE_APP_CONTROLLED && perspectiveCorrection);

		// Culling is disabled for wireframe mode.
		if (wireframe || this.disableCullingDebugFlag) { cullingMode = PolygonMode.CULL_NONE; }

		// This one is also used by all position calculations
		final VertexArray vertPos = vertices.getPositions(scaleBias);
		final int vertLen = vertPos.getVertexCount() << 2; // 4 * vertexCount.

		// Setup texture units first, if we have to use any. Texturing is done
		// by layer, with each texture unit blending on top of another.
		final int previousUnits = ACTIVE_TEXTURE_UNITS;
		ACTIVE_TEXTURE_UNITS = 0;
		if (!Mobile.M3GRenderUntexturedPolygons && !this.untexturedDebugFlag && !wireframe)
		{
			for (int slot = 0; slot < NUM_TEXTURE_UNITS; slot++)
			{
				Texture2D t = appearance.getTexture(slot);
				VertexArray texCoords = (t != null) ? vertices.getTexCoords(slot, texScaleBias) : null;

				if (texCoords != null)
				{
					// We have at least one texture, so texturing must be done.
					final int i = ACTIVE_TEXTURE_UNITS++;
					textures[i] = t;
					final boolean repS = (t.getWrappingS() == Texture2D.WRAP_REPEAT);
					final boolean repT = (t.getWrappingT() == Texture2D.WRAP_REPEAT);
					final int sBit = 1 << i, tBit = 0x10 << i;
					texRepeatMask = (texRepeatMask & ~(sBit | tBit)) | (repS ? sBit : 0) | (repT ? tBit : 0);

					textr[i].setIdentity();
					if (t.texImage != null)
					{
						textr[i].postScale(t.texImage.getWidth(), t.texImage.getHeight(), 1.0f);
					}

					t.getCompositeTransform(texcomptr);
					textr[i].postMultiply(texcomptr);

					textr[i].postTranslate(texScaleBias[1], texScaleBias[2], texScaleBias[3]);
					textr[i].postScale(texScaleBias[0], texScaleBias[0], texScaleBias[0]);

					// We only care for S and T components here, saves some time.
					if (texVerts[i] == null || (vertLen >> 1) > texVerts[i].length)
						{ texVerts[i] = new float[vertLen >> 1]; }
					transformVertices(textr[i], texCoords, texVerts[i], true);

					switch(Mobile.m3gMipmapMode)
					{
						case MODE_FORCE_DISABLE:
							mipModes[i] = getMipmapMode(Texture2D.FILTER_BASE_LEVEL);
							break;
						case MODE_APP_CONTROLLED:
							mipModes[i] = getMipmapMode(textures[i].getLevelFilter());
							break;
						case MODE_FORCE_ENABLE: // FORCE_NEAREST
							mipModes[i] = getMipmapMode(Texture2D.FILTER_NEAREST);
							break;
						case 3: // FORCE_LINEAR
							mipModes[i] = getMipmapMode(Texture2D.FILTER_LINEAR);
							break;
					}

					if(forceMipmappingDebugFlag) { mipModes[i] = getMipmapMode(Texture2D.FILTER_LINEAR); }

					// Cache the texture blend and wrapping mode here as well.
					texBlendColors[i] = t.getBlendColor();
					texBlenders[i] = getTextureBlender(((textures[i].getBlending() & 7) << 3) |
						(textures[i].texImage.getFormat() & 7));

					texWrappers[i] = getCoordWrapper(t.texImage.getWidth(), t.texImage.getHeight(),
						repS, repT, t.isNPOT());
				}
			}
		}

		for (int i = ACTIVE_TEXTURE_UNITS; i < previousUnits; i++) { textures[i] = null; }
		final boolean hasTexture = ACTIVE_TEXTURE_UNITS != 0;
		perspectiveCorrection &= hasTexture || fog != null;
		
		// Texturing mode we'll use per-pixel, saves some really complex
		// branching in rendering, depending on the render configuration (only
		// mipmap + multi-unit go through the generalized pipeline).
		texMode = getTexturingMode();

		// Done with texture transforms, next up is preparing normals for
		// lighting calculations

		final VertexArray vertNorms = vertices.getNormals();

		modelViewTr.set(this.currCamTransInv);

		// Transform mesh from local space to world space
		// Receiving a null "transform" indicates that the identity matrix must
		// be used, which just means we don't need to postMultiply.
		if (transform != null) { modelViewTr.postMultiply(transform); }

		if (vertNorms != null && material != null)
		{
			normalMatrix.set(modelViewTr);

			 // JSR-184 states that lighting is undefined for a non-invertible
			 // local-to-camera transform, and since undefined means we can treat
			 // this any way we want, we'll set the matrix as the identity and
			 // soldier onwards.
			try
			{
				normalMatrix.invert();
				normalMatrix.transpose();
			}
			catch (ArithmeticException ae)
			{
				Mobile.log(Mobile.LOG_WARNING, Graphics3D.class.getPackage().getName() + "." + Graphics3D.class.getSimpleName() + ": " + "Normal matrix not invertible. Using identity...");
				normalMatrix.setIdentity();
			}

			tr.set(modelViewTr);
			tr.postTranslate(scaleBias[1], scaleBias[2], scaleBias[3]);
			tr.postScale(scaleBias[0], scaleBias[0], scaleBias[0]);

			if (eyePos == null || vertLen > eyePos.length)
				{ eyePos = new float[vertLen]; }

			transformVertices(tr, vertPos, eyePos, false);
		}

		// Normals done, so set up the lights.
		final int numLights = (this.currLights != null) ? this.currLights.size() : 0;

		if (lightEyePos == null || lightEyePos.length < (numLights << 2))
		{
			lightEyePos = new float[numLights << 2];
			lightEyeDir = new float[numLights << 2];
		}

		for (int i = 0; i < numLights; i++)
		{
			Light light = this.currLights.get(i);
			Transform lightTrans = this.currLightTrans.get(i);

			// Compute Light World-to-Eye Transform
			tr.setIdentity();
			if (this.currCamTransInv != null) { tr.postMultiply(this.currCamTransInv); }
			if (lightTrans != null) { tr.postMultiply(lightTrans); }

			// Light Position in Eye Space
			lightVec[0] = 0.0f;
			lightVec[1] = 0.0f;
			lightVec[2] = 0.0f;
			lightVec[3] = 1.0f;
			tr.transform(lightVec);
			System.arraycopy(lightVec, 0, lightEyePos, i << 2, 4);

			// Light Direction in Eye Space (M3G's default direction is
			// [0, 0, -1, 0] due to negative Z)
			lightVec[0] = 0.0f;
			lightVec[1] = 0.0f;
			lightVec[2] = -1.0f;
			lightVec[3] = 0.0f;
			tr.transform(lightVec);

			// We also need to normalize the light direction vector.
			float dirLen = M3GMath.fastInvSqrt(lightVec[0]*lightVec[0] + lightVec[1]*lightVec[1] +
				lightVec[2]*lightVec[2]);
			if (dirLen > 0.0f)
			{
				lightVec[0] *= dirLen;
				lightVec[1] *= dirLen;
				lightVec[2] *= dirLen;
			}
			lightVec[3] = 0.0f;
			System.arraycopy(lightVec, 0, lightEyeDir, i << 2, 4);
		}


		// Now that we're done with textures, normals, and lights we transform
		// the vertices and build the triangles themselves. Follows most of the
		// same transforms as the normal step, except this time we go all the
		// way to screen space and account for scaling.

		// Apply projection matrix (Clip space)
		tr.set(projectionMatrix);

		// Transform mesh from local space to world space
		// Receiving a null "transform" indicates that the identity matrix must
		// be used, which just means we don't need to postMultiply.
		tr.postMultiply(modelViewTr);

		// Scale and translate mesh (P = (S * V) + B) in local space
		tr.postTranslate(scaleBias[1], scaleBias[2], scaleBias[3]);
		tr.postScale(scaleBias[0], scaleBias[0], scaleBias[0]);

		// Transform vertex positions
		if(vertClip == null || vertLen > vertClip.length)
			{ vertClip = new float[vertLen]; }
		transformVertices(tr, vertPos, vertClip, false);

		// The viewport matrix is scale + translation. Apply it as the triangles
		// are processed instead of transforming the sorted array again.
		// Cheapens out triangle processing a bit, even if it's not the most
		// time-consuming operation.
		tr.setIdentity();

		// Fit to viewport. Notice that Z is scaled slightly below the max limits
		// for shorts (which is -32768, 32767), this is to make sure the
		// usual depth range fits in a signed short with some headroom, so we
		// don't have to clamp it on every pixel.
		//
		// Depth follows JSR-184 setDepthRange: zw = 0.5*(far-near)*(zndc+1) + near,
		// scaled by 32200 into the short depth buffer. Getting this mapping right
		// matters: games split the depth buffer into disjoint bands (e.g. portal
		// renderers giving the world and each portal view their own range), and
		// that only works if both the scale AND the near offset are applied.
		final float zScale = 0.5f * (this.far - this.near) * 32200.0f;
		if (zScale != 0.0f)
		{
			tr.postScale(vieww * 0.5f, -viewh * 0.5f, zScale);
			tr.postTranslate(1f, -1f, 1f + (this.near * 32200.0f) / zScale);
		}
		else
		{
			// Degenerate range (near == far): depth collapses to a constant.
			tr.postScale(vieww * 0.5f, -viewh * 0.5f, 1.0f);
			tr.postTranslate(1f, -1f, this.near * 32200.0f);
		}

		// Compute visible triangles, fromVertAndTris does culling and clipping.
		final Triangle[] trisScreen = Triangle.fromVertAndTris(
			// Position and texture vertex data
			vertClip, texVerts, tr.matrix,
			// Material and shading
			material, shadingMode, twoSidedLighting, localCameraLight,
			// Normal data
			eyePos, vertNorms, normalMatrix,
			// Lights
			this.currLights, lightEyePos, lightEyeDir, scope,
			// IndexArray, clipping, winding order and perspectiveCorrection
			triangles.getIndexArray(), renderableTriangles, cullingMode, vertices,
			windingOrder == PolygonMode.WINDING_CW, perspectiveCorrection, doAntiAlias);

		if (renderableTriangles[0] == 0) { return; }

		boolean hasColors = trisScreen[0].hasVertexColors; // If one triangle has colors, all will have.

		final boolean usesDepth = this.depthEnabled && compositingMode.isDepthTestEnabled();
		final float depthUnits = compositingMode.getDepthOffsetUnits();
		final float depthFactor = compositingMode.getDepthOffsetFactor();
		final boolean hasDepthOffset = usesDepth && (depthFactor != 0.0f || depthUnits != 0.0f);
		float depthOffset = 0.0f;
		final int defVertColor = vertices.getDefaultColor();

		boolean usesMipmapping = false;

		if (hasTexture)
		{
			for (int i = 0; i < ACTIVE_TEXTURE_UNITS; i++)
			{
				texFilter[i] = getTextureFilter((byte) i, (Mobile.m3gBilinearFilterMode == MODE_FORCE_ENABLE)
					|| (Mobile.m3gBilinearFilterMode == MODE_APP_CONTROLLED &&
					((textures[i].getImageFilter() == Texture2D.FILTER_LINEAR))));

				// Saves some work below, no need for mip derivatives
				if (mipModes[i] != null)
				{
					textures[i].generateMipmaps();
					usesMipmapping = true;
				}

				// Also if any of the texture units uses REPLACE_FG for blend
				// mode, we no longer care for vertex colors.
				if(texBlenders[i] == Graphics3DPipelines.TextureBlenders.REPLACE_FG)
				{
					hasColors = false;
				}
			}
		}

		prepareRasterizer(compositingMode, usesDepth, hasColors, defVertColor, fog, perspectiveCorrection);
		if (rasterHalf)
		{
			// The first copy of each row pair in this draw must cover the whole
			// clip (the background or previous draw may differ between rows).
			final int pairs = (viewClipB + 1) >> 1;
			if (halfRows == null || halfRows.length < pairs) { halfRows = new int[pairs]; }
			Arrays.fill(halfRows, viewClipT >> 1, pairs, (viewClipL << 16) | viewClipR);
		}

		for (int tri_id = 0; tri_id < renderableTriangles[0]; tri_id++)
		{
			final Triangle tri = trisScreen[tri_id];

			final float xA = tri.xA, xB = tri.xB, xC = tri.xC;
			final float yA = tri.yA, yB = tri.yB, yC = tri.yC;

			final float dxB = xB - xA, dyB = yB - yA;
			final float dxC = xC - xA, dyC = yC - yA;
			final float denominator = dxB * dyC - dxC * dyB;

			// Degenerate triangle? Skip it.
			if (denominator > -1e-6f && denominator < 1e-6f) { continue; }

			if (wireframe)
			{
				final PlatformGraphics pgrp = (PlatformGraphics) this.target;
				int tempcolor = pgrp.getColor();
				pgrp.setColor(0xFF000000 | tri.colorA);
				pgrp.drawTriangle((int) xA, (int) yA, (int) xB, (int) yB, (int) xC, (int) yC);
				pgrp.setColor(tempcolor);
				continue;
			}

			// Check for zero height triangles or out of bounds ones before
			// doing any of the more expensive math below.
			int top = 0, mid = 1, bot = 2;
			yTop = yA; yMid = yB; yBot = yC;

			if (yMid < yTop) { int t = top; top = mid; mid = t; float yt = yTop; yTop = yMid; yMid = yt; }
			if (yBot < yTop) { int t = top; top = bot; bot = t; float yt = yTop; yTop = yBot; yBot = yt; }
			if (yBot < yMid) { int t = mid; mid = bot; bot = t; float yt = yMid; yMid = yBot; yBot = yt; }

			if ((yBot - yTop) < 1e-6f || yBot < viewClipT || yTop > viewClipB) { continue; }

			final int firstY = M3GMath.max((int) (yTop + 0.999999f), viewClipT);
			final int endY = M3GMath.min((int) (yBot + 0.999999f), viewClipB);
			if (firstY >= endY) { continue; }

			// Survived the check above? Proceed to depth and DDA setups.
			coX[0] = xA; coX[1] = xB; coX[2] = xC;
			coZ[0] = tri.zA;  coZ[1] = tri.zB;  coZ[2] = tri.zC;
			if (perspectiveCorrection)
				{ coW[0] = tri.iwA; coW[1] = tri.iwB; coW[2] = tri.iwC; }

			// Equal corners (incl. flat shading) need no color gradients.
			final int baseColor = hasColors ? tri.colorA : defVertColor;
			final boolean interpolateColor = hasColors && (tri.colorB != baseColor || tri.colorC != baseColor);
			final float invDet = (hasDepthOffset || usesMipmapping || interpolateColor)
				? M3GMath.fastReciprocal(denominator) : 0.0f;

			if (hasDepthOffset)
			{
				final float dz10 = coZ[1] - coZ[0];
				final float dz20 = coZ[2] - coZ[0];

				final float dzdx = (dz10 * dyC - dz20 * dyB) * invDet;
				final float dzdy = (dxB * dz20 - dxC * dz10) * invDet;

				final float m = M3GMath.sqrt(dzdx * dzdx + dzdy * dzdy);
				depthOffset = (depthFactor * m) + (depthUnits * 1e-7f);
			}

			// Calculate the starting vertex color with the barycentric of the
			// triangle. Then at each scanline we only need to determine the
			// left and right color spans with quick add and mult operations, and
			// at the inner pixel loop, all we need is a simple addition.
			if (interpolateColor)
			{
				final int colorA = baseColor;
				final int colorB = tri.colorB;
				final int colorC = tri.colorC;

				// To properly use additions in the triangle render loops
				// below, we need to calculate the derivatives for each
				// color channel, on each axis.
				final float dR_B = ((colorB >> 16) & 0xFF) - ((colorA >> 16) & 0xFF);
				final float dR_C = ((colorC >> 16) & 0xFF) - ((colorA >> 16) & 0xFF);
				final float dG_B = ((colorB >> 8) & 0xFF)  - ((colorA >> 8) & 0xFF);
				final float dG_C = ((colorC >> 8) & 0xFF)  - ((colorA >> 8) & 0xFF);
				final float dB_B = (colorB & 0xFF)         - (colorA & 0xFF);
				final float dB_C = (colorC & 0xFF)         - (colorA & 0xFF);
				final float dA_B = ((colorB >>> 24) & 0xFF) - ((colorA >>> 24) & 0xFF);
				final float dA_C = ((colorC >>> 24) & 0xFF) - ((colorA >>> 24) & 0xFF);

				rStepX = (dR_B * dyC - dR_C * dyB) * invDet;
				gStepX = (dG_B * dyC - dG_C * dyB) * invDet;
				bStepX = (dB_B * dyC - dB_C * dyB) * invDet;
				aStepX = (dA_B * dyC - dA_C * dyB) * invDet;

				rStepY = (dR_C * dxB - dR_B * dxC) * invDet;
				gStepY = (dG_C * dxB - dG_B * dxC) * invDet;
				bStepY = (dB_C * dxB - dB_B * dxC) * invDet;
				aStepY = (dA_C * dxB - dA_B * dxC) * invDet;

				stepA = (int) (aStepX * 65536.0f);
				stepR = (int) (rStepX * 65536.0f);
				stepG = (int) (gStepX * 65536.0f);
				stepB = (int) (bStepX * 65536.0f);
			}

			// Assign ordered vertex attributes based on their determined order
			xTop = coX[top]; xMidL = coX[mid]; xBot = coX[bot];
			zTop = coZ[top]; zMidL = coZ[mid]; zBot = coZ[bot];
			if (perspectiveCorrection) { pwTop = coW[top]; pwMidL = coW[mid]; pwBot = coW[bot]; }

			// Calculate the opposite edge at the middle vertex's Y coordinate.
			final float rHorizon = (yMid - yTop) * M3GMath.fastReciprocal(yBot - yTop);
			xMidR = xTop + rHorizon * (xBot - xTop);
			zMidR = zTop + rHorizon * (zBot - zTop);
			if (perspectiveCorrection) { pwMidR = pwTop + rHorizon * (pwBot - pwTop); }

			if (hasTexture)
			{
				final float[] uv = tri.uv;
				if (usesMipmapping)
				{
					dwdx = dwdy = 0.0f;
					if (perspectiveCorrection)
					{
						final float dwB = coW[1] - coW[0], dwC = coW[2] - coW[0];
						dwdx = (dwB * dyC - dwC * dyB) * invDet;
						dwdy = (dwC * dxB - dwB * dxC) * invDet;
					}
					
					// Only mipmapped stages need derivatives here. ST already
					// comes from 'Triangle' holding S/W and T/W when rendering
					// with perspective-correction.
					for (int i = 0, j = 0; i < ACTIVE_TEXTURE_UNITS; i++, j += 6)
					{
						if (mipModes[i] == null) { continue; }
						final float dsB = uv[j + 2] - uv[j], dsC = uv[j + 4] - uv[j];
						final float dtB = uv[j + 3] - uv[j + 1], dtC = uv[j + 5] - uv[j + 1];
						sStepX[i] = (dsB * dyC - dsC * dyB) * invDet;
						tStepX[i] = (dtB * dyC - dtC * dyB) * invDet;
						sStepY[i] = (dsC * dxB - dsB * dxC) * invDet;
						tStepY[i] = (dtC * dxB - dtB * dxC) * invDet;
					}
				}

				for (int i = 0, j = 0; i < ACTIVE_TEXTURE_UNITS; i++, j += 6)
				{
					final int a = j + (top << 1), b = j + (mid << 1), c = j + (bot << 1);
					sTop[i] = uv[a]; sMidL[i] = uv[b]; sBot[i] = uv[c];
					tTop[i] = uv[a + 1]; tMidL[i] = uv[b + 1]; tBot[i] = uv[c + 1];
					sMidR[i] = sTop[i] + rHorizon * (sBot[i] - sTop[i]);
					tMidR[i] = tTop[i] + rHorizon * (tBot[i] - tTop[i]);
				}
			}

			// Swap Midpoints if triangle left > triangle right
			if (xMidL > xMidR)
			{
				float temp;
				temp = xMidL; xMidL = xMidR; xMidR = temp;
				temp = zMidL; zMidL = zMidR; zMidR = temp;
				if (perspectiveCorrection) { temp = pwMidL; pwMidL = pwMidR; pwMidR = temp; }

				if (hasTexture)
				{
					for (int i = 0; i < ACTIVE_TEXTURE_UNITS; i++)
					{
						temp = sMidL[i]; sMidL[i] = sMidR[i]; sMidR[i] = temp;
						temp = tMidL[i]; tMidL[i] = tMidR[i]; tMidR[i] = temp;
					}
				}
			}

			// 0 width triangles get skipped entirely too.
			if (xMidR - xMidL < M3GMath.EPSILON) { continue; }

			// X gradients are common to both triangle halves.
			final float invMidSpan = M3GMath.fastReciprocal(xMidR - xMidL);
			zStep = usesDepth ? (zMidR - zMidL) * invMidSpan : 0.0f;
			pwStep = perspectiveCorrection ? (pwMidR - pwMidL) * invMidSpan : 0.0f;

			if (hasTexture)
			{
				for (int i = 0; i < ACTIVE_TEXTURE_UNITS; i++)
				{
					stepS[i] = (sMidR[i] - sMidL[i]) * invMidSpan;
					stepT[i] = (tMidR[i] - tMidL[i]) * invMidSpan;
				}
			}
			// Draw both halves of the triangle, starting with the top one. The scanline
			// range is clamped to the visible viewport, which discards clipped pixels
			// without changing the viewport mapping.
			final int middleY = (int) (yMid + 0.999999f);
			if (firstY < middleY)
			{
				renderTriangleHalf(baseColor, 0, firstY, M3GMath.min(middleY, endY), tri, interpolateColor, depthOffset);
			}
			if (endY > middleY)
			{
				renderTriangleHalf(baseColor, 1, M3GMath.max(middleY, firstY), endY, tri, interpolateColor, depthOffset);
			}
		}

		if (doAntiAlias)
		{
			for (int tri_id = 0; tri_id < renderableTriangles[0]; tri_id++)
			{
				final Triangle tri = trisScreen[tri_id];

				// TODO: Edge deduplication here. Right now this iterates
				// on ALL edges, even shared ones (we could use the index buffer
				// for this).
				final float xA = tri.xA, xB = tri.xB, xC = tri.xC;
				final float yA = tri.yA, yB = tri.yB, yC = tri.yC;

				// Skip degenerate triangles
				final float dxB = xB - xA, dyB = yB - yA;
				final float dxC = xC - xA, dyC = yC - yA;
				final float denominator = dxB * dyC - dxC * dyB;
				if (denominator > -1e-6f && denominator < 1e-6f) { continue; }

				final float zA = tri.zA, zB = tri.zB, zC = tri.zC;

				if (tri.edgeABBoundary) { drawAALine(xA, yA, zA, xB, yB, zB, usesDepth); }
				if (tri.edgeBCBoundary) { drawAALine(xB, yB, zB, xC, yC, zC, usesDepth); }
				if (tri.edgeCABoundary) { drawAALine(xC, yC, zC, xA, yA, zA, usesDepth); }
			}
		}
	}

	private synchronized void positionLights(World world, Group group)
	{
		for (int i = 0; i < group.getChildCount(); ++i)
		{
			tr.setIdentity();
			Node node = group.getChild(i);

			try
			{
				if (node instanceof Light && node.getTransformTo(world, tr))
					{ addLight((Light) node, tr); }
				else if (node instanceof Group)
					{ positionLights(world, (Group) node);}
				else if (node instanceof SkinnedMesh)
					/* A SkinnedMesh skeleton can hold lights in its own branch. */
					{ positionLights(world, ((SkinnedMesh) node).getSkeleton()); }
			}
			catch (ArithmeticException ae)
			{
				// JSR-184: lighting is undefined for a non-invertible
				// local-to-camera transform. For lights, a non-invertible
				// world transform can happen if the node chain contains a
				// degenerate scale. Treat it as identity so the light still
				// contributes instead of disappearing (which would make the
				// mesh fall back to the white defaultColor).
				if (node instanceof Light)
				{
					tr.setIdentity();
					addLight((Light) node, tr);
				}
				else if (node instanceof Group)
					{ positionLights(world, (Group) node);}
				else if (node instanceof SkinnedMesh)
					{ positionLights(world, ((SkinnedMesh) node).getSkeleton()); }
			}
		}
	}

	public synchronized void resetLights()
	{
		this.currLights.clear();
		this.currLightTrans.clear();
	}

	public synchronized void setCamera(Camera camera, Transform transform)
	{
		this.currCam = camera;

		/* If no transform is given, the identity matrix is used as per JSR-184. */
		if (transform == null)
		{
			this.currCamTrans.setIdentity();
			this.currCamTransInv.setIdentity();
		}
		else /* Else, set the transform and its inverse accordingly. */
		{
			this.currCamTrans.set(transform);
			this.currCamTransInv.set(transform);
		}
		this.currCamTransInv.invert(); /* This one will execute regardless of the given transform above. */
	}

	public synchronized void setDepthRange(float near, float far)
	{
		/* As per JSR-184, throw IllegalArgumentException if the received near and/or far planes have unsupported values. */
		if (near < 0 || far < 0 || 1 < near || 1 < far) { throw new IllegalArgumentException("The requested Depth Range values are invalid."); }
		else
		{
			this.near=near;
			this.far=far;
		}
	}

	public synchronized void setLight(int index, Light light, Transform transform)
	{
		/* As per JSR-184, throw IndexOutOfBoundsException if index < 0 or index > CurrentAmountOfLights. */
		if (index < 0 || index >= MAX_LIGHTS) { throw new IndexOutOfBoundsException("Tried to modify a Light on an out-of-bounds index."); }

		/* If no transform is received, use the identity matrix. */
		if (transform == null) { transform = new Transform(); }

		// Indices are NOT supposed to change here,
		// so we're simply updating the arrays at the index,
		// even if any new value is null.
		this.currLights.set(index, light);
		this.currLightTrans.set(index, transform);
	}

	public synchronized void setViewport(int x, int y, int width, int height)
	{
		/* As per JSR-184, throw IllegalArgumentException if the received width and height are < 0, or beyond the max allowed. */
		if (width <= 0 || height <= 0 || width > MAX_VIEWPORT_WIDTH || height > MAX_VIEWPORT_HEIGHT)
			{ throw new IllegalArgumentException("Tried to set a viewport of unsupported size."); }

		this.viewx = x;
		this.viewy = y;
		this.vieww = width;
		this.viewh = height;

		/*
		 * As per JSR-184, the viewport can be freely repositioned relative to the
		 * rendering target without rebinding; parts outside the target clip rectangle
		 * are silently clipped off without affecting projection. The depth buffer is
		 * indexed by physical target pixel, so it survives this unchanged.
		 */
		if (this.target != null) { updateViewportClip(); }
	}


	/* Helper Methods */

	/*
	 * Recomputes the visible part of the viewport: its intersection with the target
	 * clip rectangle, expressed in viewport-local coordinates. Rasterization clamps
	 * its loops to these bounds, which discards clipped pixels without altering the
	 * viewport-to-screen mapping (and therefore the projection), as per JSR-184.
	 */
	private synchronized void updateViewportClip()
	{
		final int viewOriginX = originX + viewx, viewOriginY = originY + viewy;
		viewClipL = M3GMath.max(0, M3GMath.min(vieww, targetClipX - viewOriginX));
		viewClipT = M3GMath.max(0, M3GMath.min(viewh, targetClipY - viewOriginY));
		viewClipR = M3GMath.max(viewClipL, M3GMath.min(vieww, targetClipX + targetClipW - viewOriginX));
		viewClipB = M3GMath.max(viewClipT, M3GMath.min(viewh, targetClipY + targetClipH - viewOriginY));
	}

	/*
	 * Renders a Sprite3D as a screen-aligned textured rectangle, following the same
	 * math as the JSR-184 Reference Implementation (m3g_sprite.c, m3gGetSpriteCoordinates):
	 * the node origin and half-unit axis vectors are measured in eye space, re-aligned
	 * to the screen axes, projected, and the resulting NDC quad is rasterized directly
	 * with the sprite's crop as texture source.
	 */
	private synchronized void renderSprite(Sprite3D sprite, Transform transform, int alphaFactor)
	{
		final Image2D spr = sprite.image;
		final Appearance appearance = sprite.getAppearance();

		// As per JSR-184, a Sprite3D with no appearance (or no image) is not rendered.
		if (spr == null || appearance == null) { return; }

		// JSR-184 scope culling, same rule as for meshes.
		if ((sprite.getScope() & this.currCam.getScope()) == 0) { return; }

		// The crop rectangle keeps its sign; negative dimensions flip the image on that axis.
		final int cropX = sprite.getCropX(), cropY = sprite.getCropY();
		int cropW = sprite.getCropWidth(), cropH = sprite.getCropHeight();
		final boolean flipX = cropW < 0, flipY = cropH < 0;
		if (flipX) { cropW = -cropW; }
		if (flipY) { cropH = -cropH; }
		if (cropW == 0 || cropH == 0) { return; }

		// Intersect the crop rectangle with the image rectangle; nothing to render without overlap.
		final int isectX = M3GMath.max(cropX, 0), isectY = M3GMath.max(cropY, 0);
		final int isectW = M3GMath.min(cropX + cropW, spr.getWidth()) - isectX;
		final int isectH = M3GMath.min(cropY + cropH, spr.getHeight()) - isectY;
		if (isectW <= 0 || isectH <= 0) { return; }

		// Model-view: the sprite's rotation/scale only affect its size, never its screen alignment.
		tr.set(this.currCamTransInv);
		if (transform != null) { tr.postMultiply(transform); }

		// Origin and half-unit axis points in eye space (affine transform, w stays 1).
		final float[] eye = spriteVertices;
		eye[0] = eye[1] = eye[2] = eye[5] = eye[6] = eye[8] = eye[10] = 0f;
		eye[3] = eye[7] = eye[11] = 1f;
		eye[4] = eye[9] = 0.5f;
		tr.transform(eye);
		final float ox = eye[0]/eye[3], oy = eye[1]/eye[3], oz = eye[2]/eye[3];
		final float dx0 = eye[4]/eye[7] - ox, dy0 = eye[5]/eye[7] - oy, dz0 = eye[6]/eye[7] - oz;
		final float dx1 = eye[8]/eye[11] - ox, dy1 = eye[9]/eye[11] - oy, dz1 = eye[10]/eye[11] - oz;
		final float halfUnitX = M3GMath.sqrt(dx0*dx0 + dy0*dy0 + dz0*dz0);
		final float halfUnitY = M3GMath.sqrt(dx1*dx1 + dy1*dy1 + dz1*dz1);

		// Project the origin plus screen-aligned extent points.
		this.currCam.getProjection(projectionMatrix);
		final float[] clip = spriteVertices;
		clip[0] = clip[8] = ox; clip[4] = ox + halfUnitX;
		clip[1] = clip[5] = oy; clip[9] = oy + halfUnitY;
		clip[2] = clip[6] = clip[10] = oz;
		clip[3] = clip[7] = clip[11] = 1f;
		projectionMatrix.transform(clip);
		if (clip[3] <= 0f || clip[7] <= 0f || clip[11] <= 0f) { return; }

		float ndcX = clip[0]/clip[3], ndcY = clip[1]/clip[3];

		// Our depth buffer is now comprised of short values, so ndcZ has to be
		// mapped by the JSR-184 depth range equation, zw = 0.5*(far-near)*(zndc+1)
		// + near, and then scaled by the same factor used by the buffer, with a
		// small margin for safety, just like when rendering meshes.
		short ndcZ = (short) ((0.5f * (this.far - this.near) * (clip[2]/clip[3] + 1.0f) + this.near) * 32200.0f);

		float halfW = M3GMath.abs(clip[4]/clip[7] - ndcX);
		float halfH = M3GMath.abs(clip[9]/clip[11] - ndcY);

		if (sprite.isScaled())
		{
			// Adjust the position and size according to the (possibly partly outside) crop rectangle.
			final float unitX = halfW / (float) cropW, unitY = halfH / (float) cropH;
			ndcX -= (2*cropX + cropW - 2*isectX - isectW) * unitX;
			ndcY += (2*cropY + cropH - 2*isectY - isectH) * unitY;
			halfW = unitX * isectW;
			halfH = unitY * isectH;
		}
		else
		{
			// Non-scaled sprites take their size in pixels from the crop rectangle.
			ndcX -= (float)(2*cropX + cropW - 2*isectX - isectW) / (float) vieww;
			ndcY += (float)(2*cropY + cropH - 2*isectY - isectH) / (float) viewh;
			halfW = (float) isectW / (float) vieww;
			halfH = (float) isectH / (float) viewh;
		}

		// NDC -> viewport-relative pixels (same mapping as the triangle rasterizer).
		final float sx0 = (ndcX - halfW + 1f) * vieww * 0.5f;
		final float sx1 = (ndcX + halfW + 1f) * vieww * 0.5f;
		final float sy0 = (1f - (ndcY + halfH)) * viewh * 0.5f;
		final float sy1 = (1f - (ndcY - halfH)) * viewh * 0.5f;
		final float spanX = sx1 - sx0, spanY = sy1 - sy0;
		if (spanX <= 0f || spanY <= 0f) { return; }

		final int pixL = M3GMath.max(M3GMath.roundPositive(sx0), viewClipL);
		final int pixR = M3GMath.min(M3GMath.roundPositive(sx1), viewClipR);
		final int pixT = M3GMath.max(M3GMath.roundPositive(sy0), viewClipT);
		final int pixB = M3GMath.min(M3GMath.roundPositive(sy1), viewClipB);
		if (pixL >= pixR || pixT >= pixB) { return; }

		final CompositingMode compositingMode = appearance.getCompositingMode() != null ? appearance.getCompositingMode() : defaultCompositing;
		final Fog fog = Mobile.m3gDisableFog ? null : appearance.getFog();
		final int alphaThreshold = (int) (compositingMode.getAlphaThreshold() * 255);
		final boolean depthTest = compositingMode.isDepthTestEnabled() && isDepthBufferEnabled();
		final boolean depthWrite = depthTest && compositingMode.isDepthWriteEnabled();
		if (depthWrite) { needsDepthClear = true; }
		float fogFactor = 255.0f;
		int intFogFactor = 255;
		final int fogRB = fog != null ? fog.getColor() & 0x00FF00FF : 0;
		final int fogG = fog != null ? (fog.getColor() >> 8) & 0xFF : 0;
		final Graphics3DPipelines.CompositingBlender blender = getCompositingBlender(compositingMode.getBlending());
		final boolean replace = blender == Graphics3DPipelines.CompositingBlenders.REPLACE;

		// The Sprite3D has the same depth for its entire area, so we only need
		// to calculate fog once.
		if (fog != null)
		{
			// Distance in eye space along the camera's viewing axis
			final float zEye = -oz;
			final float invFogDiv = M3GMath.fastReciprocal(fog.getFarDistance() - fog.getNearDistance());

			if (fog.getMode() == Fog.LINEAR)
			{
				fogFactor = M3GMath.max(0, M3GMath.min(1, (fog.getFarDistance() - zEye) * invFogDiv));
			}
			else { fogFactor = M3GMath.exp(-fog.getDensity() * zEye); }

			intFogFactor = (int) M3GMath.min(255.0f, fogFactor * 256.0f);
		}

		// Take divisions out of the inner loops. Multiply by reciprocal instead
		final float invSpanX = M3GMath.fastReciprocal(spanX);
		final float invSpanY = M3GMath.fastReciprocal(spanY);

		// Use DDA on the inner loop to reduce heavy float math per-pixel.
		float uStep = isectW * invSpanX;
		float uStart = (pixL + 0.5f - sx0) * invSpanX * isectW;

		if (flipX)
		{
			uStart = isectW - uStart;
			uStep = -uStep;
		}

		for (int y = pixT; y < pixB; y++)
		{
			// Odd scanlines just copy from even ones in half res mode.
			if(Mobile.halfResM3GRaster && (y & 1) != 0)
			{
				if (y > viewClipT && viewClipR > viewClipL)
				{
					System.arraycopy(rasterData, (originY + viewy + (y - 1)) * canvasWidth + originX + viewx + viewClipL,
						rasterData, (originY + viewy + y) * canvasWidth + originX + viewx + viewClipL, viewClipR - viewClipL);
				}
				continue;
			}

			final float v = (y + 0.5f - sy0) * invSpanY;
			int texY = isectY + (int) ((flipY ? 1f - v : v) * isectH);
			if (texY < isectY) { texY = isectY; } else if (texY >= isectY + isectH) { texY = isectY + isectH - 1; }
			texY = spr.isPOT ? (texY << spr.widthShift) : (texY * spr.width);

			final int rasterIdxY = (originY + viewy + y) * canvasWidth + originX + viewx;
			int rasterIdx = rasterIdxY + pixL;
			float u = uStart;

			for (int x = pixL; x < pixR; x++, rasterIdx++, u += uStep)
			{
				// Depth test against the same buffer, index and convention used by triangles.
				if (depthTest && this.depthBuffer[rasterIdx] < ndcZ) { continue; }

				int texX = isectX + (int) u;
				if (texX < isectX) { texX = isectX; } else if (texX >= isectX + isectW) { texX = isectX + isectW - 1; }

				int paintPixel = spr.image[texY + texX];
				int alpha = (((paintPixel >>> 24) * alphaFactor) >> 8);

				if (alpha < alphaThreshold || alpha == 0) { continue; }

				if (fog != null)
				{
					int pixRB = paintPixel & 0x00FF00FF;
					int pixG  = (paintPixel >> 8) & 0xFF;

					int outRB = (fogRB + (((pixRB - fogRB) * intFogFactor) >> 8)) & 0x00FF00FF;
					int outG  = fogG + (((pixG - fogG) * intFogFactor) >> 8);

					paintPixel = (paintPixel & 0xFF000000) | outRB | (outG << 8);
				}

				rasterData[rasterIdx] = replace ? paintPixel : blender.blend(rasterData[rasterIdx], paintPixel, alpha);

				if (depthWrite) { this.depthBuffer[rasterIdx] = ndcZ; }
			}
		}
	}

	// All rasterizer state is fixed for a whole submesh. So just specialize
	// the whole thing.
	private void prepareRasterizer(CompositingMode cm, boolean test, boolean hasColors,
		int defaultColor, Fog fog, boolean perspective)
	{
		rasterDepthTest = test;
		rasterDepthWrite = test && cm.isDepthWriteEnabled();
		if (rasterDepthWrite) { needsDepthClear = true; }
		rasterColorWrite = cm.isColorWriteEnabled();
		rasterThreshold = (int) (cm.getAlphaThreshold() * 255);
		rasterPerspective = perspective;
		rasterHalf = Mobile.halfResM3GRaster;
		rasterDither = (Mobile.m3gDitheringMode == MODE_FORCE_ENABLE)
			|| (Mobile.m3gDitheringMode == MODE_APP_CONTROLLED && (hints & DITHER) != 0);
		correctionSpan = Math.max(1, Math.min(32, Mobile.m3gPerspCorrSubFactor + 1));
		fogMode = fog != null ? fog.getMode() : 0;
		if (fog != null)
		{
			invFogDiv = M3GMath.fastReciprocal(fog.getFarDistance() - fog.getNearDistance());
			fogFarNorm = fog.getFarDistance() * invFogDiv;
			fogDensity = fog.getDensity();
			fogRB = fog.getColor() & 0x00FF00FF;
			fogG = (fog.getColor() >> 8) & 0xFF;
		}

		// So, super specialized optimization plan: First texture unit is the
		// only one where we know the base color we'll work with. For a good
		// chunk of M3G apps, that default color is going to be white (it's
		// what VertexBuffer defaults to) which is faster to blend against a
		// texel with its specialized blend modes for RGB and RGBA. So this
		// should speed up all cases where texturing is needed and the mesh
		// has no vertex colors, and also uses the default white color.
		if (ACTIVE_TEXTURE_UNITS != 0 && !hasColors && defaultColor == 0xFFFFFFFF)
		{
			if (texBlenders[0] == Graphics3DPipelines.TextureBlenders.MODULATE_RGB)
				{ texBlenders[0] = Graphics3DPipelines.TextureBlenders.WHITE_RGB; }
			else if (texBlenders[0] == Graphics3DPipelines.TextureBlenders.MODULATE_RGBA)
				{ texBlenders[0] = Graphics3DPipelines.TextureBlenders.WHITE_RGBA; }
		}

		spanMode = SPAN_GENERAL;
		if (rasterDither || !rasterColorWrite) { return; }
		if (fog != null)
		{
			if (!hasColors && texMode == TexturingModes.SINGLE_UNIT_NOMIP &&
				texFilter[0] != TextureFilters.BILINEAR)
			{
				spanMode = SPAN_NEAREST_FOG;
			}
			return;
		}

		if (ACTIVE_TEXTURE_UNITS == 0 && currAlphaFactor == 256 &&
			compBlender == Graphics3DPipelines.CompositingBlenders.REPLACE) { spanMode = SPAN_COLOR; }
		else if (!hasColors && texMode == TexturingModes.SINGLE_UNIT_NOMIP &&
			texFilter[0] != TextureFilters.BILINEAR)
		{
			spanMode = SPAN_NEAREST;
			// Default sampler and no framebuffer blending: leave all perspective
			// and wrap handling out of this span loop.
			if (!perspective && currAlphaFactor == 256 &&
				compBlender == Graphics3DPipelines.CompositingBlenders.REPLACE &&
				texWrappers[0] == Graphics3DPipelines.TextureWrappers.POT_REPEAT &&
				(texBlenders[0] == Graphics3DPipelines.TextureBlenders.REPLACE_FG ||
				 texBlenders[0] == Graphics3DPipelines.TextureBlenders.WHITE_RGB ||
				 texBlenders[0] == Graphics3DPipelines.TextureBlenders.WHITE_RGBA))
			{
				spanMode = SPAN_AFFINE;
			}
		}
	}

	// Solid-color span, no need to do any texturing
	private void solidSpan(int pos, int end, float z, int color)
	{
		if ((color >>> 24) < rasterThreshold) { return; }
		if ((color >>> 24) == 0) { color |= 0xFF000000; }
		final int[] dst = rasterData;
		if (!rasterDepthTest) { Arrays.fill(dst, pos, end, color); return; }
		final short[] depth = depthBuffer;
		final boolean write = rasterDepthWrite;
		final float dz = zStep;
		for (; pos < end; pos++, z += dz)
		{
			final short zz = (short) z;
			if (depth[pos] < zz) { continue; }
			if (write) { depth[pos] = zz; }
			dst[pos] = color;
		}
	}

	// Interpolated color span, only blending needed is between vertex colors
	private void smoothSpan(int pos, int end, float z, int a, int r, int g, int b)
	{
		final int[] dst = rasterData;
		final short[] depth = depthBuffer;
		final boolean test = rasterDepthTest, write = rasterDepthWrite;
		final int threshold = rasterThreshold;
		final int da = stepA, dr = stepR, dg = stepG, db = stepB;
		final float dz = zStep;
		for (; pos < end; pos++, z += dz, a += da, r += dr, g += dg, b += db)
		{
			final short zz = (short) z;
			if (test && depth[pos] < zz) { continue; }
			int pixel = ((a << 8) & 0xFF000000) | (r & 0x00FF0000) | ((g >> 8) & 0xFF00) | ((b >> 16) & 0xFF);
			if ((pixel >>> 24) < threshold) { continue; }
			if ((pixel >>> 24) == 0) { pixel |= 0xFF000000; }
			if (write) { depth[pos] = zz; }
			dst[pos] = pixel;
		}
	}

	// Affine-mapped span, no need for perspective correction or any expensive
	// texturing math.
	private void affineSpan(int pos, int end, float z)
	{
		final int[] dst = rasterData;
		final short[] depth = depthBuffer;
		final boolean test = rasterDepthTest, write = rasterDepthWrite;
		final int threshold = rasterThreshold;
		final Image2D img = textures[0].texImage;
		final int[] src = img.image;
		final int maskS = img.width - 1, maskT = img.height - 1, shift = img.widthShift;
		final boolean modulate = texBlenders[0] != Graphics3DPipelines.TextureBlenders.REPLACE_FG;
		final int forceAlpha = texBlenders[0] == Graphics3DPipelines.TextureBlenders.WHITE_RGB ? 0xFF000000 : 0;
		final float ds = stepS[0], dt = stepT[0], dz = zStep;
		float s = curS[0], t = curT[0];
		for (; pos < end; pos++, z += dz, s += ds, t += dt)
		{
			final short zz = (short) z;
			if (test && depth[pos] < zz) { continue; }
			
			final int u = (int) (s + 32768.0f) & maskS;
			final int v = (int) (t + 32768.0f) & maskT;
			int pixel = src[(v << shift) + u];
			if (modulate)
			{ 
				final int nzero = (pixel & 0x007F7F7F) + 0x007F7F7F;
				pixel = (pixel - ((nzero & pixel & 0x00808080) >>> 7)) | forceAlpha;
			}
			if ((pixel >>> 24) < threshold) { continue; }
			if ((pixel >>> 24) == 0) { pixel |= 0xFF000000; }
			if (write) { depth[pos] = zz; }
			dst[pos] = pixel;
		}
	}

	// Base-level nearest with a constant primary color.
	private void nearestSpan(int pos, int end, float z, float pw, int color)
	{
		final int[] dst = rasterData;
		final short[] depth = depthBuffer;
		final Image2D img = textures[0].texImage;
		final int[] src = img.image;
		final int width = img.width, height = img.height;
		final int maxS = width - 1, maxT = height - 1;
		final boolean mask = texWrappers[0] == Graphics3DPipelines.TextureWrappers.POT_REPEAT;
		final boolean clamp = texWrappers[0] == Graphics3DPipelines.TextureWrappers.CLAMP;
		final Graphics3DPipelines.TextureBlender tex = texBlenders[0];
		final boolean white = tex == Graphics3DPipelines.TextureBlenders.WHITE_RGB ||
			tex == Graphics3DPipelines.TextureBlenders.WHITE_RGBA;
		final int forceAlpha = tex == Graphics3DPipelines.TextureBlenders.WHITE_RGB ? 0xFF000000 : 0;
		final int blendColor = texBlendColors[0];
		final Graphics3DPipelines.CompositingBlender blender = compBlender;
		final boolean replace = blender == Graphics3DPipelines.CompositingBlenders.REPLACE;
		final boolean test = rasterDepthTest, write = rasterDepthWrite;
		final boolean perspective = rasterPerspective;
		final int threshold = rasterThreshold, factor = currAlphaFactor;
		final float dz = zStep, dpw = pwStep;
		final float ds = stepS[0], dt = stepT[0];
		float s = curS[0], t = curT[0];
		float invPw = perspective ? M3GMath.fastReciprocal(pw) : 1.0f;
		float di = 0.0f;
		final int span = correctionSpan;

		while (pos < end)
		{
			int stop = end;
			if (perspective)
			{
				final float denom = pw * (pw + dpw * span);
				di = Float.intBitsToFloat(0x7EF127EA - Float.floatToRawIntBits(denom));
				di = di * (2.0f - denom * di);
				di = -pwStep * di;
				if (stop - pos > span) { stop = pos + span; }
			}
			
			for (; pos < stop; pos++, z += dz, s += ds, t += dt, pw += dpw, invPw += di)
			{
				final short zz = (short) z;
				if (test && depth[pos] < zz) { continue; }
				int u = (int) (s * invPw + 32768.0f) - 32768;
				int v = (int) (t * invPw + 32768.0f) - 32768;
				if (mask) { u &= maxS; v &= maxT; }
				else if (clamp)
				{
					u = u < 0 ? 0 : (u > maxS ? maxS : u);
					v = v < 0 ? 0 : (v > maxT ? maxT : v);
				}
				else
				{
					u = Graphics3DPipelines.repeat(u, width);
					v = Graphics3DPipelines.repeat(v, height);
				}
				int pixel = src[v * width + u];
				if (white)
				{
					final int nzero = (pixel & 0x007F7F7F) + 0x007F7F7F;
					pixel = (pixel - ((nzero & pixel & 0x00808080) >>> 7)) | forceAlpha;
				}
				else if (tex != Graphics3DPipelines.TextureBlenders.REPLACE_FG)
					{ pixel = tex.blend(color, pixel, blendColor); }
					
				final int alpha = ((pixel >>> 24) * factor) >> 8;
				if (alpha < threshold) { continue; }
				if (alpha == 0) { pixel |= 0xFF000000; }
				if (write) { depth[pos] = zz; }
				dst[pos] = replace ? pixel : blender.blend(dst[pos], pixel, alpha);
			}
		}
	}

	// Base-level nearest with a constant primary color and fog.
	private void nearestFogSpan(int pos, int end, float z, float pw, int color)
	{
		final int[] dst = rasterData;
		final short[] depth = depthBuffer;
		final Image2D img = textures[0].texImage;
		final int[] src = img.image;
		final int width = img.width, height = img.height;
		final int maxS = width - 1, maxT = height - 1;
		final boolean mask = texWrappers[0] == Graphics3DPipelines.TextureWrappers.POT_REPEAT;
		final boolean clamp = texWrappers[0] == Graphics3DPipelines.TextureWrappers.CLAMP;
		final Graphics3DPipelines.TextureBlender tex = texBlenders[0];
		final boolean white = tex == Graphics3DPipelines.TextureBlenders.WHITE_RGB ||
			tex == Graphics3DPipelines.TextureBlenders.WHITE_RGBA;
		final int forceAlpha = tex == Graphics3DPipelines.TextureBlenders.WHITE_RGB ? 0xFF000000 : 0;
		final int blendColor = texBlendColors[0];
		final Graphics3DPipelines.CompositingBlender blender = compBlender;
		final boolean replace = blender == Graphics3DPipelines.CompositingBlenders.REPLACE;
		final boolean test = rasterDepthTest, write = rasterDepthWrite;
		final boolean perspective = rasterPerspective;
		final int threshold = rasterThreshold, factor = currAlphaFactor;
		final float dz = zStep, dpw = pwStep;
		final float ds = stepS[0], dt = stepT[0];
		float s = curS[0], t = curT[0];
		float invPw = perspective ? M3GMath.fastReciprocal(pw) : 1.0f;
		float di = 0.0f;
		final int span = correctionSpan;
		final int fogRedBlue = fogRB, fogGreen = fogG;
		int fogFactor = 65535, stepFogFactor = 0;

		while (pos < end)
		{
			int stop = end;
			if (perspective)
			{
				final float denom = pw * (pw + dpw * span);
				di = Float.intBitsToFloat(0x7EF127EA - Float.floatToRawIntBits(denom));
				di = di * (2.0f - denom * di);
				di = -pwStep * di;
				if (stop - pos > span) { stop = pos + span; }

				float zEyeStart = invPw;
				float zEyeEnd = invPw + di * span;

				float fStart, fEnd;
				if (fogMode == Fog.LINEAR)
				{
					fStart = (fogFarNorm - zEyeStart * invFogDiv) * 256.0f;
					fEnd   = (fogFarNorm - zEyeEnd   * invFogDiv) * 256.0f;
				}
				else
				{
					fStart = M3GMath.exp(-fogDensity * zEyeStart) * 256.0f;
					fEnd   = M3GMath.exp(-fogDensity * zEyeEnd)   * 256.0f;
				}

				fogFactor = (int) ((fStart < 0.0f ? 0.0f : (fStart > 255.0f ? 255.0f : fStart)) * 256.0f);
				stepFogFactor = (int) (((fEnd < 0.0f ? 0.0f : (fEnd > 255.0f ? 255.0f : fEnd)) - (fogFactor * 0.00390625f)) * INV_SPAN_TABLE[span] * 256.0f);
			}

			for (; pos < stop; pos++, z += dz, s += ds, t += dt, pw += dpw, invPw += di, fogFactor += stepFogFactor)
			{
				final short zz = (short) z;
				if (test && depth[pos] < zz) { continue; }
				int u = (int) (s * invPw + 32768.0f) - 32768;
				int v = (int) (t * invPw + 32768.0f) - 32768;
				if (mask) { u &= maxS; v &= maxT; }
				else if (clamp)
				{
					u = u < 0 ? 0 : (u > maxS ? maxS : u);
					v = v < 0 ? 0 : (v > maxT ? maxT : v);
				}
				else
				{
					u = Graphics3DPipelines.repeat(u, width);
					v = Graphics3DPipelines.repeat(v, height);
				}
				int pixel = src[v * width + u];
				if (white)
				{
					final int nzero = (pixel & 0x007F7F7F) + 0x007F7F7F;
					pixel = (pixel - ((nzero & pixel & 0x00808080) >>> 7)) | forceAlpha;
				}
				else if (tex != Graphics3DPipelines.TextureBlenders.REPLACE_FG)
					{ pixel = tex.blend(color, pixel, blendColor); }

				final int alpha = ((pixel >>> 24) * factor) >> 8;
				if (alpha < threshold) { continue; }
				if (alpha == 0) { pixel |= 0xFF000000; }
				if (write) { depth[pos] = zz; }
				final int fAmount = fogFactor >> 8;
				int pixRB = pixel & 0x00FF00FF;
				int pixG = (pixel >> 8) & 0xFF;
				int outRB = (fogRedBlue + (((pixRB - fogRedBlue) * fAmount) >> 8)) & 0x00FF00FF;
				int outG = fogGreen + (((pixG - fogGreen) * fAmount) >> 8);
				pixel = (pixel & 0xFF000000) | outRB | (outG << 8);
				dst[pos] = replace ? pixel : blender.blend(dst[pos], pixel, alpha);
			}
		}
	}

	private synchronized void renderTriangleHalf(int baseColor, int half, int yStart, int yEnd,
		Triangle triScreen, boolean hasColors, float depthOffset)
	{
		final int units = ACTIVE_TEXTURE_UNITS;
		final float dz = zStep, dpw = pwStep;
		float yDiv = half == 0 ? M3GMath.fastReciprocal(yMid - yTop) : M3GMath.fastReciprocal(yBot - yMid);

		float subY = yStart - (half == 0 ? yTop : yMid);

		float dxL_dy  = (half == 0 ? xMidL - xTop : xBot - xMidL) * yDiv;
		float dxR_dy  = (half == 0 ? xMidR - xTop : xBot - xMidR) * yDiv;
		float dzL_dy  = (half == 0 ? zMidL - zTop  : zBot - zMidL)  * yDiv;
		float dpwL_dy = rasterPerspective ? (half == 0 ? pwMidL - pwTop : pwBot - pwMidL) * yDiv : 0.0f;

		for (int i = 0; i < units; i++)
		{
			dsL_dy[i] = (half == 0 ? sMidL[i] - sTop[i] : sBot[i] - sMidL[i]) * yDiv;
			dtL_dy[i] = (half == 0 ? tMidL[i] - tTop[i] : tBot[i] - tMidL[i]) * yDiv;
			sL[i] = (half == 0 ? sTop[i] : sMidL[i]) + subY * dsL_dy[i];
			tL[i] = (half == 0 ? tTop[i] : tMidL[i]) + subY * dtL_dy[i];
		}

		float xL  = (half == 0 ? xTop  : xMidL)  + subY * dxL_dy;
		float xR  = (half == 0 ? xTop  : xMidR)  + subY * dxR_dy;
		float zL  = (half == 0 ? zTop  : zMidL)  + subY * dzL_dy;
		float pwL = rasterPerspective ? (half == 0 ? pwTop : pwMidL) + subY * dpwL_dy : 0.0f;

		int rowIdx = (originY + viewy + yStart) * canvasWidth + originX + viewx;

		for (int y = yStart; y < yEnd; y++, xL += dxL_dy, xR += dxR_dy, zL += dzL_dy, pwL += dpwL_dy, rowIdx += canvasWidth)
		{
			int ixL, ixR;
			// Odd scanlines just copy from even ones in half res mode.
			if (rasterHalf && (y & 1) != 0)
			{
				if (y > viewClipT && viewClipR > viewClipL)
				{
					// Preserve copy order: delaying all copies until the end can
					// duplicate a later triangle that never touched this odd row.
					final int pending = halfRows[y >> 1];
					if (pending != 0)
					{
						final int left = pending >>> 16, right = pending & 0xFFFF;
						System.arraycopy(rasterData, rowIdx + left - canvasWidth,
							rasterData, rowIdx + left, right - left);
						halfRows[y >> 1] = 0;
					}
				}

				ixL = ixR = 0;
			}
			else
			{
				ixL = (int) (xL + 0.999999f);
				ixR = (int) (xR + 0.999999f);
				if (ixL < viewClipL) { ixL = viewClipL; }
				if (ixR > viewClipR) { ixR = viewClipR; }
			}

			// Even clipped or duplicated scanlines must advance the left edge.
			final float diffX = ixL - xL;
			for (int i = 0; i < units; i++)
			{
				if (ixL < ixR)
				{
					curS[i] = sL[i] + diffX * stepS[i];
					curT[i] = tL[i] + diffX * stepT[i];
				}
				sL[i] += dsL_dy[i];
				tL[i] += dtL_dy[i];
			}
			if (ixL >= ixR) { continue; }

			final int pos = rowIdx + ixL, end = rowIdx + ixR;
			final float z = rasterDepthTest ? zL + diffX * dz + depthOffset : 0.0f;
			
			if (rasterDepthTest && end - pos >= 16 && depthBuffer[pos] < (short) z &&
				depthBuffer[end - 1] < (short) (z + dz * (end - pos - 1)))
			{
				final short[] depth = depthBuffer;
				int probe = pos + 1;
				float pz = z + dz;
				while (probe < end && depth[probe] < (short) pz) { probe++; pz += dz; }
				if (probe == end) { continue; }
			}

			if (rasterHalf && rasterColorWrite)
			{
				final int pending = halfRows[y >> 1];
				final int left = pending == 0 ? ixL : M3GMath.min(ixL, pending >>> 16);
				final int right = M3GMath.max(ixR, pending & 0xFFFF);
				halfRows[y >> 1] = (left << 16) | right;
			}

			if (spanMode == SPAN_AFFINE) { affineSpan(pos, end, z); continue; }
			if (spanMode == SPAN_COLOR && !hasColors) { solidSpan(pos, end, z, baseColor); continue; }

			int deltaA = 0, deltaR = 0, deltaG = 0, deltaB = 0;
			// Do we have vertex colors? If so, get the span edges' colors here,
			// that way, the inner loop only needs to do a simple addition.
			if (hasColors)
			{
				final int colorA = baseColor;
				final float dx = ixL - triScreen.xA;
				final float dy = y - triScreen.yA;

				// Everyone goes to 16.16 fixed point, innermost X loop can get colors right away
				// with this.
				deltaA = (int) ((((colorA >> 24) & 0xFF) + dx * aStepX + dy * aStepY) * 65536.0f);
				deltaR = (int) ((((colorA >> 16) & 0xFF) + dx * rStepX + dy * rStepY) * 65536.0f);
				deltaG = (int) ((((colorA >> 8)  & 0xFF) + dx * gStepX + dy * gStepY) * 65536.0f);
				deltaB = (int) (((colorA & 0xFF)         + dx * bStepX + dy * bStepY) * 65536.0f);
			}

			if (spanMode == SPAN_COLOR) { smoothSpan(pos, end, z, deltaA, deltaR, deltaG, deltaB); continue; }

			final float pw = rasterPerspective ? pwL + diffX * dpw : 0.0f;
			if (spanMode == SPAN_NEAREST_FOG) { nearestFogSpan(pos, end, z, pw, baseColor); }
			else if (spanMode == SPAN_NEAREST) { nearestSpan(pos, end, z, pw, baseColor); }
			else
			{
				generalSpan(pos, ixL, ixR, y, z, pw, baseColor, hasColors, deltaA, deltaR, deltaG, deltaB);
			}
		}
	}

	// Pretty much the original code from renderTriangleHalf, but with some
	// cleanups, and only used when absolutely necessary.
	private void generalSpan(int rasterIdx, int ixL, int ixR, int y, float z, float pw,
		int defVertColor, boolean hasColors, int deltaA, int deltaR, int deltaG, int deltaB)
	{
		final int[] dst = rasterData;
		final short[] depth = depthBuffer;
		final int da = stepA, dr = stepR, dg = stepG, db = stepB;
		final int alphaFactor = currAlphaFactor, alphaThreshold = rasterThreshold;
		final boolean usesDepth = rasterDepthTest, usesDepthWrite = rasterDepthWrite;
		final boolean doPerspective = rasterPerspective, colorEnabled = rasterColorWrite;
		final float dz = zStep, dpw = pwStep;
		final int pCorrSpanLen = correctionSpan;
		final Graphics3DPipelines.CompositingBlender blender = compBlender;
		final boolean replace = blender == Graphics3DPipelines.CompositingBlenders.REPLACE;
		final boolean singleBase = texMode == TexturingModes.SINGLE_UNIT_NOMIP;
		final boolean hasTexture = ACTIVE_TEXTURE_UNITS != 0;
		final TextureFilter filter = texFilter[0];
		final Image2D baseImage = singleBase ? textures[0].texImage : null;
		final boolean mask = singleBase && filter == TextureFilters.NEAREST_POT &&
			texWrappers[0] == Graphics3DPipelines.TextureWrappers.POT_REPEAT;
		final Graphics3DPipelines.TextureBlender tex = texBlenders[0];
		final int blendColor = texBlendColors[0];
		final float ds = stepS[0], dt = stepT[0];
		final boolean doDither = rasterDither, hasFog = fogMode != 0;
		final int fogRedBlue = fogRB, fogGreen = fogG;
		int fogFactor = 65535, stepFogFactor = 0;

		float s = curS[0], t = curT[0];
		float invPw = doPerspective ? M3GMath.fastReciprocal(pw) : 1.0f;
		float stepInvPw = 0.0f;
		int x = ixL;
		while (x < ixR)
		{
			int stop = ixR;
			if (doPerspective)
			{
				if (stop - x > pCorrSpanLen) { stop = x + pCorrSpanLen; }
				final float denom = pw * (pw + dpw * pCorrSpanLen);
				stepInvPw = Float.intBitsToFloat(0x7EF127EA - Float.floatToRawIntBits(denom));
				stepInvPw = stepInvPw * (2.0f - denom * stepInvPw);
				stepInvPw = -pwStep * stepInvPw;

				// Compute start and end fog factors for this correction span
				if (hasFog)
				{
					float zEyeStart = invPw;
					float zEyeEnd = invPw + stepInvPw * pCorrSpanLen;

					float fStart, fEnd;
					if (fogMode == Fog.LINEAR)
					{
						fStart = (fogFarNorm - zEyeStart * invFogDiv) * 256.0f;
						fEnd   = (fogFarNorm - zEyeEnd   * invFogDiv) * 256.0f;
					}
					else
					{
						fStart = M3GMath.exp(-fogDensity * zEyeStart) * 256.0f;
						fEnd   = M3GMath.exp(-fogDensity * zEyeEnd)   * 256.0f;
					}

					fogFactor = (int) ((fStart < 0.0f ? 0.0f : (fStart > 255.0f ? 255.0f : fStart)) * 256.0f);
					// This one bears a bit of explanation as we aren't just clamping and multiplying
					// by 256 to use fixed point:
					// The stepping factor is calculated by unscaling the start factor (0.00390625f is 1/256), then
					// scaling by delta (invSpanLen * 256).
					stepFogFactor = (int) (((fEnd < 0.0f ? 0.0f : (fEnd > 255.0f ? 255.0f : fEnd)) - (fogFactor * 0.00390625f)) * INV_SPAN_TABLE[pCorrSpanLen] * 256.0f);
				}
			}

			for (; x < stop; x++, rasterIdx++, z += dz, pw += dpw,
				invPw += stepInvPw, fogFactor += stepFogFactor)
			{
				final short zz = (short) z;
				if (usesDepth && depth[rasterIdx] < zz)
				{
					// Occluded pixels must still advance every interpolant.
					if (hasColors) { deltaA += da; deltaR += dr; deltaG += dg; deltaB += db; }
					if (singleBase) { s += ds; t += dt; }
					else if (hasTexture)
					{
						for (int i = 0; i < ACTIVE_TEXTURE_UNITS; i++) { curS[i] += stepS[i]; curT[i] += stepT[i]; }
					}
					continue;
				}

				int pixel = defVertColor;
				if (hasColors)
				{
					pixel = ((deltaA << 8) & 0xFF000000) | (deltaR & 0x00FF0000) | ((deltaG >> 8) & 0xFF00) | ((deltaB >> 16) & 0xFF);
					deltaA += da; deltaR += dr; deltaG += dg; deltaB += db;
				}
				if (singleBase)
				{
					if (mask)
					{
						final int u = (int) (s * invPw + 32768.0f) & (baseImage.width - 1);
						final int v = (int) (t * invPw + 32768.0f) & (baseImage.height - 1);
						pixel = tex.blend(pixel, baseImage.image[(v << baseImage.widthShift) + u], blendColor);
					}
					else { pixel = filter.filterTexture(s * invPw, t * invPw, 0, baseImage, pixel); }
					s += ds; t += dt;
				}
				else if (hasTexture) { pixel = texMode.applyTexture(invPw, x, y, pixel); }

				final int alpha = ((pixel >>> 24) * alphaFactor) >> 8;
				if (alpha < alphaThreshold) { continue; }
				if (alpha == 0) { pixel |= 0xFF000000; }
				if (usesDepthWrite) { depth[rasterIdx] = zz; }
				if (!colorEnabled) { continue; }

				if (hasFog)
				{
					final int fAmount = fogFactor >> 8;
					int pixRB = pixel & 0x00FF00FF;
					int pixG = (pixel >> 8) & 0xFF;
					int outRB = (fogRedBlue + (((pixRB - fogRedBlue) * fAmount) >> 8)) & 0x00FF00FF;
					int outG = fogGreen + (((pixG - fogGreen) * fAmount) >> 8);
					pixel = (pixel & 0xFF000000) | outRB | (outG << 8);
				}
				if (doDither) { pixel = dither(pixel, x, y); }
				dst[rasterIdx] = replace ? pixel : blender.blend(dst[rasterIdx], pixel, alpha);
			}
		}
	}

	private void clearToTarget(Background background, Image2D bgImg, int borderColor)
	{
		final int cropX = background.getCropX(), cropY = background.getCropY();
		int cropW = background.getCropWidth(), cropH = background.getCropHeight();
		if (cropW <= 0) { cropW = bgImg.getWidth(); }
		if (cropH <= 0) { cropH = bgImg.getHeight(); }

		final boolean repeatX = background.getImageModeX() == Background.REPEAT;
		final boolean repeatY = background.getImageModeY() == Background.REPEAT;
		final boolean doDither = (Mobile.m3gDitheringMode == MODE_FORCE_ENABLE)
			|| (Mobile.m3gDitheringMode == MODE_APP_CONTROLLED && (this.hints & DITHER) != 0);

		final int bgW = bgImg.getWidth();
		final int bgH = bgImg.getHeight();
		final int stepX = (cropW << 16) / vieww;
		final int stepY = (cropH << 16) / viewh;
		final int firstX = (cropX << 16) + viewClipL * stepX;
		final int width = viewClipR - viewClipL;
		final int[] src = bgImg.image;
		final boolean copyRow = !doDither && src != rasterData && stepX == 65536 &&
			firstX >= 0 && (firstX >> 16) + width <= bgW;

		// The same column map is used by every output row. BORDER pixels
		// outside the image keep the clear color while REPEAT wraps
		// independently.
		if (!copyRow)
		{
			if (backgroundColumns == null || backgroundColumns.length < vieww)
				{ backgroundColumns = new int[vieww]; }
			for (int x = viewClipL, sx = firstX; x < viewClipR; x++, sx += stepX)
			{
				int tx = sx >> 16;
				if (tx < 0 || tx >= bgW) { tx = repeatX ? Graphics3DPipelines.repeat(tx, bgW) : -1; }
				backgroundColumns[x] = tx;
			}
		}

		int row = (originY + viewy + viewClipT) * canvasWidth + originX + viewx;
		for (int py = viewClipT; py < viewClipB; py++, row += canvasWidth)
		{
			int ty = ((cropY << 16) + py * stepY) >> 16;
			if (ty < 0 || ty >= bgH)
			{
				if (!repeatY)
				{
					Arrays.fill(rasterData, row + viewClipL, row + viewClipR, borderColor);
					continue;
				}
				ty = Graphics3DPipelines.repeat(ty, bgH);
			}
			final int srcRow = ty * bgW;
			if (copyRow)
			{
				System.arraycopy(src, srcRow + (firstX >> 16), rasterData, row + viewClipL, width);
				continue;
			}
			for (int px = viewClipL; px < viewClipR; px++)
			{
				final int tx = backgroundColumns[px];
				if (tx < 0) { rasterData[row + px] = borderColor; continue; }
				final int pixel = src[srcRow + tx];
				rasterData[row + px] = doDither ? dither(pixel, px, py) : pixel;
			}
		}
	}

	private static int dither(int paintPixel, int px, int py)
	{
		int dither = (((px ^ py) & 1) << 3) | ((py & 1) << 2) | (((px ^ py) & 2) << 1) | ((py & 2) >> 1);

		// Saturate red and blue in parallel, using the spare bit above
		// each byte to generate a mask of 255 if the add overflowed.
		int rb = (paintPixel & 0x00FF00FF) + dither * 0x10001;
		int carry = rb & 0x01000100;
		rb = (rb | (carry - (carry >>> 8))) & 0x00FF00FF;
		int g = ((paintPixel >>> 8) & 0xFF) + dither;
		g = (g | ((255 - g) >> 31)) & 0xFF;
		return (paintPixel & 0xFF000000) | (g << 8) | rb;
	}

	// Antialiasing here is done by just drawing antialiased lines over the
	// already drawn geometry. This one is pretty much just Wu's line drawing
	// algorithm, but modified to handle depth, and sample pixels around the
	// center one to be drawn.
	private final void drawAALine(float x0, float y0, float z0, float x1, float y1, float z1, boolean usesDepth)
	{
		float dx = x1 - x0;
		float dy = y1 - y0;

		// If it's a steep line, that means AA must shift from horizontal to
		// vertical stepping.
		boolean steep = (dy < 0 ? -dy : dy) > (dx < 0 ? -dx : dx);

		if (steep)
		{
			float tmp = x0; x0 = y0; y0 = tmp;
			tmp = x1; x1 = y1; y1 = tmp;
			dx = x1 - x0;
			dy = y1 - y0;
		}

		if (x0 > x1)
		{
			float tmp = x0; x0 = x1; x1 = tmp;
			tmp = y0; y0 = y1; y1 = tmp;
			tmp = z0; z0 = z1; z1 = tmp;
			dx = -dx;
			dy = -dy;
		}

		// No sense in trying to AA lines that are just a dot.
		if (dx == 0.0f) { return; }

		float invDx = M3GMath.fastReciprocal(dx);
		int xStart = (int)(x0 + 0.5f);
		int xEnd = (int)(x1 + 0.5f);
		
		int yGradient = (int)((dy * invDx) * 65536.0f);
		int yGrad = (int)((y0 + (dy * invDx) * (xStart - x0)) * 65536.0f + 0.5f);

		float zStep = (z1 - z0) * invDx;
		int zGradient = (int)(zStep * 65536.0f);
		int zGrad = (int)((z0 + zStep * (xStart - x0)) * 65536.0f + 0.5f);

		// Main interpolation loop
		for (int x = xStart; x < xEnd; x++)
		{
			final int yInt = yGrad >> 16;
			final int frac = (yGrad >> 8) & 0xFF;

			if(usesDepth)
			{
				if (steep)
				{
					plotAALinePixel(yInt,     x, zGrad >> 16, 255 - frac, usesDepth);
					plotAALinePixel(yInt + 1, x, zGrad >> 16, frac,    usesDepth);
				}
				else
				{
					plotAALinePixel(x, yInt,     zGrad >> 16, 255 - frac, usesDepth);
					plotAALinePixel(x, yInt + 1, zGrad >> 16, frac,    usesDepth);
				}
			}
			else
			{
				if (steep)
				{
					plotAALinePixel(yInt + 1, x, zGrad >> 16, frac,    usesDepth);
				}
				else
				{
					plotAALinePixel(x, yInt + 1, zGrad >> 16, frac,    usesDepth);
				}
			}

			zGrad += zGradient;
			yGrad += yGradient;
		}
	}

	// Z can be an int here, removes the need to cast stuff to short above and we
	// know values will be in short range for comparison anyway.
	private final void plotAALinePixel(int x, int y, int z, int alpha, boolean usesDepth)
	{
		// Pixels that are going to be nearly invisible may as well be ignored.
		if (alpha <= 10) { return; }

		// Bound checks are a bit more lenient, as we do sample a grid around the center pixel.
		if (x < viewClipL + 1 || x >= viewClipR - 1 || y < viewClipT + 1 || y >= viewClipB - 1) { return; }

		final int rasterIdx = (originY + viewy + y) * canvasWidth + originX + viewx + x;
		final short[] zBuffer = this.depthBuffer;
		final int[] rData = this.rasterData;
		final int bg = rData[rasterIdx];

		int fgIdx = -1;

		if (usesDepth)
		{
			short currentZ = zBuffer[rasterIdx];

			// Is occluded? DO NOT AA! This improves performance and also
			// prevents occluded geometry from drawing ghosts.
			if (currentZ < (z - 4)) { return; }

			int AAsum = 0, nIdx = rasterIdx + AA_SAMPLE_OFFSETS[0];
			// We trigger AA on any edge that doesn't resolve to the same
			// depth as its immediately connected pixels.
			short zN = zBuffer[nIdx];
			AAsum |= (zN - z);
			if (zN < currentZ) { fgIdx = nIdx; }
			
			nIdx = rasterIdx + AA_SAMPLE_OFFSETS[1];
			zN = zBuffer[nIdx];
			AAsum |= (zN - z);
			if (zN < currentZ) { fgIdx = nIdx; }
			
			nIdx = rasterIdx + AA_SAMPLE_OFFSETS[2];
			zN = zBuffer[nIdx];
			AAsum |= (zN - z);
			if (zN < currentZ) { fgIdx = nIdx; }
			
			nIdx = rasterIdx + AA_SAMPLE_OFFSETS[3];
			zN = zBuffer[nIdx];
			AAsum |= (zN - z);
			if (zN < currentZ) { fgIdx = nIdx; }

			// We must only antialias silhouettes, this is to prevent
			// the line algorithm from over-blurring connected geometry.
			if (AAsum == 0) { return; }
		}
		else
		{
			// If we don't have depth, we fallback to simple color checks on
			// neighbor pixels for AA.
		   for (int i = 0; i < 4; i++)
			{
				int nIdx = rasterIdx + AA_SAMPLE_OFFSETS[i];
				if (rData[nIdx] != bg)
				{
					fgIdx = nIdx;
					break;
				}
			}
		}

		if (fgIdx == -1) { return; }

		// If we're on an outer pixel, we sample the foreground object's
		// texture color, otherwise may as well just reuse the current bg pixel
		int fg = rData[fgIdx];

		// If fg and bg are identical in color
		// (e.g. a flat, coplanar surface), no AA is needed at all.
		if (fg == bg) { return; }

		// We don't need any complex blending here, just make sure the coverage
		// is properly smoothed out with some alpha modulation.
		int bgRB = bg & 0x00FF00FF;
		int fgRB = fg & 0x00FF00FF;
		int outRB = ((fgRB * alpha + bgRB * (255 - alpha)) >> 8) & 0x00FF00FF;

		int bgAG = (bg >>> 8) & 0x00FF00FF;
		int fgAG = (fg >>> 8) & 0x00FF00FF;
		int outAG = ((fgAG * alpha + bgAG * (255 - alpha)) >> 8) & 0x00FF00FF;

		rData[rasterIdx] = outRB | (outAG << 8);
	}

	// Retained mode render order helpers.

	private void checkRenderOpQueueSize(int minCapacity)
	{
		if (minCapacity > renderIndices.length)
		{
			int newCapacity = renderIndices.length * 2;
			if (newCapacity < minCapacity) { newCapacity = minCapacity; }
			final int[] indices = new int[newCapacity];
			final int[] intData = new int[newCapacity * 3];
			final Object[] objData = new Object[newCapacity * 4];
			final int[] alpha = new int[newCapacity];
			final float[] distance = new float[newCapacity];
			System.arraycopy(renderIndices, 0, indices, 0, renderOpCount);
			System.arraycopy(renderIntData, 0, intData, 0, renderOpCount * 3);
			System.arraycopy(renderObjData, 0, objData, 0, renderOpCount * 4);
			System.arraycopy(renderAlphaData, 0, alpha, 0, renderOpCount);
			System.arraycopy(renderDistanceData, 0, distance, 0, renderOpCount);
			renderIndices = indices;
			renderIntData = intData;
			renderObjData = objData;
			renderAlphaData = alpha;
			renderDistanceData = distance;
		}
	}

	// What we do when queuing things up for rendering is that we just
	// store their references in global arrays, and sort their drawing order,
	// that way, no extra memory is used for this functionality.
	private Transform nodeTransform(int depth)
	{
		if (depth == nodeTransforms.size()) { nodeTransforms.add(new Transform()); }
		return nodeTransforms.get(depth);
	}

	private void queueNode(Node node, Transform transform, int parentAlpha, int depth)
	{
		// Node not renderable? Skip it and its children.
		if (!node.isRenderingEnabled() && !drawHiddenNodesDebugFlag) { return; }

		// Effective alpha factor: ancestors multiplied in, see renderAlphaData.
		final int alphaFactor = (parentAlpha * (int) (node.getAlphaFactor() * 256.0f)) >> 8;

		if (node instanceof Mesh)
		{
			Mesh mesh = (Mesh) node;
			int subMeshes = mesh.getSubmeshCount();
			// Posed buffer: skinning/morphing results are internal, see Mesh.getPosedVertexBuffer()
			VertexBuffer vertices = mesh.getPosedVertexBuffer();
			for (int i = 0; i < subMeshes; i++)
			{
				if (mesh.getAppearance(i) != null)
				{
					// Queue the submesh for rendering
					queueRenderOp(vertices, mesh.getIndexBuffer(i), mesh.getAppearance(i), transform, node.getScope(), alphaFactor);
				}
			}

			/*
			 * Per JSR-184, the skeleton group of a SkinnedMesh is a regular
			 * scene graph branch: it is traversed just like any other branch
			 * during rendering. This is what allows, for example, a character
			 * to render a separate weapon mesh attached to its hand bone.
			 */
			if (node instanceof SkinnedMesh)
			{
				Group skeleton = ((SkinnedMesh) node).getSkeleton();
				if (skeleton != null)
				{
					Transform sktr = nodeTransform(depth);
					skeleton.getCompositeTransform(sktr);
					if (transform != null) { sktr.preMultiply(transform); }
					queueNode(skeleton, sktr, alphaFactor, depth + 1);
				}
			}
		}
		else if (node instanceof Sprite3D)
		{
			Sprite3D sprite = (Sprite3D) node;
			// Sprites with no appearance are ignored per specification
			if (sprite.getAppearance() != null)
			{
				// Queue the Sprite3D for rendering
				queueRenderOp(sprite, null, sprite.getAppearance(), transform, sprite.getScope(), alphaFactor);
			}
		}
		else if (node instanceof Group)
		{
			Node child = ((Group) node).firstChild;
			if (child != null)
			{
				do
				{
					if (child instanceof Sprite3D || child instanceof Mesh || child instanceof Group)
					{
						Transform nodetr = nodeTransform(depth);
						child.getCompositeTransform(nodetr);
						if (transform != null) { nodetr.preMultiply(transform); }

						queueNode(child, nodetr, alphaFactor, depth + 1);
					}
					child = child.right;
				}
				while (child != ((Group) node).firstChild);
			}
		}
	}

	private void queueRenderOp(Object geomOrSprite, IndexBuffer triangles, Appearance appearance, Transform transform, int scope, int alphaFactor)
	{
		checkRenderOpQueueSize(renderOpCount + 1);

		final CompositingMode cm = appearance.getCompositingMode();
		final boolean blended = (cm != null) && (cm.getBlending() != CompositingMode.REPLACE);

		// Store primitive int data: layer, blended flag, scope
		final int intIdx = renderOpCount * 3;
		renderIntData[intIdx + 0] = appearance.getLayer();
		renderIntData[intIdx + 1] = blended ? 1 : 0;
		renderIntData[intIdx + 2] = scope;
		renderAlphaData[renderOpCount] = alphaFactor;

		// Then its object data that's used for rendering:
		// Order: [VertexBuffer / Sprite3D], [IndexBuffer / null], Appearance, Transform
		final int objIdx = renderOpCount * 4;
		renderObjData[objIdx + 0] = geomOrSprite;
		renderObjData[objIdx + 1] = triangles;
		renderObjData[objIdx + 2] = appearance;

		// And copy the transform data to prevent corruptions caused by data
		// reuse (Node getting a transform from another for example)
		Transform tr = (Transform) renderObjData[objIdx + 3];
		if (tr == null)
		{
			tr = new Transform();
			renderObjData[objIdx + 3] = tr;
		}

		if (transform != null) { tr.set(transform); }
		else { tr.setIdentity(); }

		// Calculate camera distance for depth sorting within layers
		float dist = 0.0f;
		if (this.currCamTransInv != null)
		{
			float bx = 0.0f, by = 0.0f, bz = 0.0f;
			if (geomOrSprite instanceof VertexBuffer)
			{
				float[] bias = ((VertexBuffer) geomOrSprite).positionBias;
				if (bias != null) { bx = bias[0]; by = bias[1]; bz = bias[2]; }
			}
			float wx, wy, wz;
			if (transform != null)
			{
				float[] tm = transform.matrix;
				wx = tm[0] * bx + tm[1] * by + tm[2] * bz + tm[3];
				wy = tm[4] * bx + tm[5] * by + tm[6] * bz + tm[7];
				wz = tm[8] * bx + tm[9] * by + tm[10] * bz + tm[11];
			}
			else
			{
				wx = bx; wy = by; wz = bz;
			}
			float[] camMat = this.currCamTransInv.matrix;
			float eyeZ = camMat[8] * wx + camMat[9] * wy + camMat[10] * wz + camMat[11];
			dist = -eyeZ;
		}
		renderDistanceData[renderOpCount] = dist;

		renderIndices[renderOpCount] = renderOpCount;
		renderOpCount++;
	}

	// Insertion sort here just like in Triangle.java: Minimal space complexity,
	// and i doubt this will ever amount to a measurable runtime impact.
	// Triangle sorting takes <0.1% already and we'll often have far less
	// objects in a scene than triangles for a single mesh.
	private void flushRenderQueue()
	{
		if (renderOpCount <= 0) { return; }

		for (int i = 1; i < renderOpCount; i++)
		{
			int keyIndex = renderIndices[i];
			int keyIntIdx = keyIndex * 3;

			int keyLayer = renderIntData[keyIntIdx + 0];
			int keyBlended = renderIntData[keyIntIdx + 1];
			float keyDist = renderDistanceData[keyIndex];

			int j = i - 1;
			while (j >= 0)
			{
				int curIndex = renderIndices[j];
				int curIntIdx = curIndex * 3;
				int curLayer = renderIntData[curIntIdx + 0];
				int curBlended = renderIntData[curIntIdx + 1];
				float curDist = renderDistanceData[curIndex];

				boolean swap;
				if (curLayer != keyLayer)
				{
					swap = curLayer > keyLayer;
				}
				else if (curBlended != keyBlended)
				{
					// Opaque (0) before blended (1)
					swap = curBlended > keyBlended;
				}
				else if (curBlended != 0)
				{
					// Blended: back-to-front (furthest rendered first, so larger dist comes first)
					swap = curDist < keyDist;
				}
				else
				{
					// Opaque: front-to-back (closest rendered first, so smaller dist comes first)
					swap = curDist > keyDist;
				}

				if (swap)
				{
					renderIndices[j + 1] = renderIndices[j];
					j--;
				}
				else { break; }
			}
			renderIndices[j + 1] = keyIndex;
		}

		// Objects are sorted, so just draw them out.
		for (int i = 0; i < renderOpCount; i++)
		{
			int op = renderIndices[i];
			int objIdx = op * 4;

			Object obj = renderObjData[objIdx + 0];
			Appearance appearance = (Appearance) renderObjData[objIdx + 2];
			Transform transform = (Transform) renderObjData[objIdx + 3];
			int scope = renderIntData[op * 3 + 2];

			// Do not draw incomplete operations.
			if (obj == null || appearance == null) { continue; }

			final int alphaFactor = renderAlphaData[op];

			if (obj instanceof Sprite3D) { renderSprite((Sprite3D) obj, transform, alphaFactor); }
			else { renderSubmesh((VertexBuffer) obj, (IndexBuffer) renderObjData[objIdx + 1], appearance, transform, scope, alphaFactor); }
		}
	}

	// Gets a specific compositing mode blender for use in rendering operations.
	// Doing it this way instead of the prior "blendCompositing" method with a
	// switch-case provides a noticeable performance boost, as now we only
	// need to call this once per submesh, rather than per pixel.
	private final Graphics3DPipelines.CompositingBlender getCompositingBlender(int blendMode)
	{
		switch (blendMode)
		{
			case CompositingMode.REPLACE:
				return Graphics3DPipelines.CompositingBlenders.REPLACE;
			case CompositingMode.ALPHA:
				return Graphics3DPipelines.CompositingBlenders.ALPHA;
			case CompositingMode.ALPHA_ADD:
				return Graphics3DPipelines.CompositingBlenders.ALPHA_ADD;
			case CompositingMode.MODULATE:
				return Graphics3DPipelines.CompositingBlenders.MODULATE;
			case CompositingMode.MODULATE_X2:
				return Graphics3DPipelines.CompositingBlenders.MODULATE_X2;
			default:
				return Graphics3DPipelines.CompositingBlenders.PASSTHROUGH;
		}
	}

	// Gets a specific texture blender for use in rendering operations.
	// Doing it this way instead of the prior "blendTexture" method with a
	// massive switch-case provides a major performance boost, as now we only
	// need to call this once per submesh, rather than per pixel.
	private final Graphics3DPipelines.TextureBlender getTextureBlender(int funcMode)
	{
		switch (funcMode)
		{
			// RGB and LUMINANCE are opaque by default, so REPLACE and
			// DECAL may also return them outright.
			case ((Texture2D.FUNC_REPLACE & 7) << 3) | (Image2D.RGB & 7):
			case ((Texture2D.FUNC_DECAL & 7) << 3)   | (Image2D.RGB & 7):
			case ((Texture2D.FUNC_REPLACE & 7) << 3) | (Image2D.LUMINANCE & 7):
			case ((Texture2D.FUNC_REPLACE & 7) << 3) | (Image2D.RGBA & 7):
			case ((Texture2D.FUNC_REPLACE & 7) << 3) | (Image2D.LUMINANCE_ALPHA & 7):
				return Graphics3DPipelines.TextureBlenders.REPLACE_FG;

			case ((Texture2D.FUNC_REPLACE & 7) << 3) | (Image2D.ALPHA & 7):
				return Graphics3DPipelines.TextureBlenders.REPLACE_ALPHA;

			case ((Texture2D.FUNC_ADD & 7) << 3) | (Image2D.RGB & 7):
			case ((Texture2D.FUNC_ADD & 7) << 3) | (Image2D.LUMINANCE & 7):
				return Graphics3DPipelines.TextureBlenders.ADD_RGB;

			case ((Texture2D.FUNC_ADD & 7) << 3) | (Image2D.RGBA & 7):
			case ((Texture2D.FUNC_ADD & 7) << 3) | (Image2D.LUMINANCE_ALPHA & 7):
				return Graphics3DPipelines.TextureBlenders.ADD_RGBA;

			case ((Texture2D.FUNC_ADD & 7) << 3) | (Image2D.ALPHA & 7):
			case ((Texture2D.FUNC_BLEND & 7) << 3) | (Image2D.ALPHA & 7):
			case ((Texture2D.FUNC_MODULATE & 7) << 3) | (Image2D.ALPHA & 7):
				return Graphics3DPipelines.TextureBlenders.ALPHA_MUL;

			case ((Texture2D.FUNC_BLEND & 7) << 3) | (Image2D.RGBA & 7):
			case ((Texture2D.FUNC_BLEND & 7) << 3) | (Image2D.LUMINANCE_ALPHA & 7):
				return Graphics3DPipelines.TextureBlenders.BLEND_RGBA;

			case ((Texture2D.FUNC_BLEND & 7) << 3) | (Image2D.RGB & 7):
			case ((Texture2D.FUNC_BLEND & 7) << 3) | (Image2D.LUMINANCE & 7):
				return Graphics3DPipelines.TextureBlenders.BLEND_RGB;

			case ((Texture2D.FUNC_DECAL & 7) << 3) | (Image2D.RGBA & 7):
				return Graphics3DPipelines.TextureBlenders.DECAL_RGBA;

			case ((Texture2D.FUNC_MODULATE & 7) << 3) | (Image2D.RGBA & 7):
			case ((Texture2D.FUNC_MODULATE & 7) << 3) | (Image2D.LUMINANCE_ALPHA & 7):
				return Graphics3DPipelines.TextureBlenders.MODULATE_RGBA;

			case ((Texture2D.FUNC_MODULATE & 7) << 3) | (Image2D.RGB & 7):
			case ((Texture2D.FUNC_MODULATE & 7) << 3) | (Image2D.LUMINANCE & 7):
				return Graphics3DPipelines.TextureBlenders.MODULATE_RGB;

			default:
				return Graphics3DPipelines.TextureBlenders.PASSTHROUGH;
		}
	}

	// Same reasoning as the ones above
	public Graphics3DPipelines.TextureWrapper getCoordWrapper(int w, int h,
		boolean repeatS, boolean repeatT, boolean isNPOT)
	{
		if (!repeatS && !repeatT) { return Graphics3DPipelines.TextureWrappers.CLAMP; }
		if (!isNPOT) { return Graphics3DPipelines.TextureWrappers.POT_REPEAT; }
		return Graphics3DPipelines.TextureWrappers.NPOT_REPEAT;
	}

	public Graphics3DPipelines.MipmapMode getMipmapMode(int levelFilter)
	{
		if (levelFilter == Texture2D.FILTER_BASE_LEVEL) { return null; }
		if (levelFilter == Texture2D.FILTER_NEAREST) { return Graphics3DPipelines.MipmapModes.NEAREST; }
		return Graphics3DPipelines.MipmapModes.LINEAR;
	}

	public TexturingMode getTexturingMode()
	{
		if (ACTIVE_TEXTURE_UNITS == 0) { return TexturingModes.NO_UNIT; }
		if (ACTIVE_TEXTURE_UNITS == 1 && mipModes[0] != null) { return TexturingModes.SINGLE_UNIT; }
		if (ACTIVE_TEXTURE_UNITS == 1 && mipModes[0] == null) { return TexturingModes.SINGLE_UNIT_NOMIP; }
		else
		{
			// If any of them has mipmapping, we get the slowest path
			for(int i = 0; i < ACTIVE_TEXTURE_UNITS; i++)
			{
				if(mipModes[i] != null) { return TexturingModes.MULTI_UNIT; }
			}
			return TexturingModes.MULTI_UNIT_NOMIP;
		}
		
	}

	public TextureFilter getTextureFilter(byte unitIdx, boolean bilinear)
	{
		if (!bilinear && textures[unitIdx].texImage.isPOT) { return TextureFilters.NEAREST_POT; }
		else if (!bilinear) { return TextureFilters.NEAREST; }
		return TextureFilters.BILINEAR;
	}


	// This part of the pipeline is much faster by staying here, otherwise the
	// amount of variables we'd need to pass into these calls on
	// Graphics3DPipelins would destroy any performance gain of separating
	// these texturing modes.
	interface TexturingMode { int applyTexture(float invPw, int x, int y, int pixel); }

	static class TexturingModes
	{
		static final TexturingMode NO_UNIT = new TexturingMode()
		{
			@Override
			public int applyTexture(float invPw, int x, int y, int pixel) { return pixel; }
		};

		static final TexturingMode SINGLE_UNIT_NOMIP = new TexturingMode()
		{
			@Override
			public int applyTexture(float invPw, int x, int y, int pixel)
			{
				pixel = texFilter[0].filterTexture(curS[0] * invPw, curT[0] * invPw, 0, textures[0].texImage, pixel);

				curS[0] += stepS[0];
				curT[0] += stepT[0];
				return pixel;
			}
		};

		static final TexturingMode MULTI_UNIT_NOMIP = new TexturingMode()
		{
			@Override
			public int applyTexture(float invPw, int x, int y, int pixel)
			{
				for (int i = 0; i < ACTIVE_TEXTURE_UNITS; i++)
				{
					pixel = texFilter[i].filterTexture(curS[i] * invPw, curT[i] * invPw, i, textures[i].texImage, pixel);

					curS[i] += stepS[i];
					curT[i] += stepT[i];
				}
				return pixel;
			}
		};

		static final TexturingMode SINGLE_UNIT = new TexturingMode()
		{
			@Override
			public int applyTexture(float invPw, int x, int y, int pixel)
			{
				float s = curS[0] * invPw;
				float t = curT[0] * invPw;

				final Texture2D texture = textures[0];
				final int level = mipModes[0].selectLevel(texture, s, t,
					sStepX[0], tStepX[0], sStepY[0], tStepY[0], dwdx, dwdy, invPw, x, y);
				final float scale = texture.mipScales[level];
				pixel = texFilter[0].filterTexture(s * scale, t * scale, 0, texture.mipmaps[level], pixel);

				curS[0] += stepS[0];
				curT[0] += stepT[0];
				return pixel;
			}
		};

		static final TexturingMode MULTI_UNIT = new TexturingMode()
		{
			@Override
			public int applyTexture(float invPw, int x, int y, int pixel)
			{
				for (int i = 0; i < ACTIVE_TEXTURE_UNITS; i++)
				{
					float s = curS[i] * invPw;
					float t = curT[i] * invPw;

					final Texture2D texture = textures[i];
					Image2D targetImage = texture.texImage;
					if (mipModes[i] != null)
					{
						final int level = mipModes[i].selectLevel(texture, s, t,
							sStepX[i], tStepX[i], sStepY[i], tStepY[i], dwdx, dwdy, invPw, x, y);
						final float scale = texture.mipScales[level];
						targetImage = texture.mipmaps[level];
						s *= scale;
						t *= scale;
					}

					pixel = texFilter[i].filterTexture(s, t, i, targetImage, pixel);

					curS[i] += stepS[i];
					curT[i] += stepT[i];
				}
				return pixel;
			}
		};
	}


	// This one is also faster staying here.
	interface TextureFilter { int filterTexture(float s, float t, int unitIdx, Image2D targetImage, int pixel); }

	static class TextureFilters
	{
		static final TextureFilter NEAREST = new TextureFilter()
		{
			@Override
			public int filterTexture(float s, float t, int unitIdx, Image2D targetImage, int pixel)
			{
				final int texCoord = texWrappers[unitIdx].wrap((int) (s + 32768.0f) - 32768,
					(int) (t + 32768.0f) - 32768, targetImage.width, targetImage.height);

				return texBlenders[unitIdx].blend(pixel,
					targetImage.image[((texCoord >>> 16) * targetImage.width) + (texCoord & 0xFFFF)],
					texBlendColors[unitIdx]);
			}
		};

		static final TextureFilter NEAREST_POT = new TextureFilter()
		{
			@Override
			public int filterTexture(float s, float t, int unitIdx, Image2D targetImage, int pixel)
			{
				final int maxS = targetImage.width - 1, maxT = targetImage.height - 1;
				int u = (int) (s + 32768.0f) - 32768;
				int v = (int) (t + 32768.0f) - 32768;
				if (texWrappers[unitIdx] == Graphics3DPipelines.TextureWrappers.POT_REPEAT)
				{
					u &= maxS;
					v &= maxT;
				}
				else
				{
					u = u < 0 ? 0 : (u > maxS ? maxS : u);
					v = v < 0 ? 0 : (v > maxT ? maxT : v);
				}
				return texBlenders[unitIdx].blend(pixel, targetImage.image[(v << targetImage.widthShift) + u], texBlendColors[unitIdx]);
			}
		};

		static final TextureFilter BILINEAR = new TextureFilter()
		{
			@Override
			public int filterTexture(float s, float t, int unitIdx, Image2D targetImage, int pixel)
			{
				final int texW = targetImage.width;
				final int texH = targetImage.height;
				// Shift s and t by 0.5 on the texel center for OpenGL-like filtering,
				final int sFixed = (int) (s * 256.0f) - 128;
				final int tFixed = (int) (t * 256.0f) - 128;
		
				final int x0, x1, y0, y1;
				final int stMask = 0x11 << unitIdx;
				if (targetImage.isPOT && (texRepeatMask & stMask) == stMask)
				{
					x0 = (sFixed >> 8) & (texW - 1);
					y0 = (tFixed >> 8) & (texH - 1);
					x1 = (x0 + 1) & (texW - 1);
					y1 = (y0 + 1) & (texH - 1);
				}
				else
				{
					final int xy0 = texWrappers[unitIdx].wrap(sFixed >> 8, tFixed >> 8, texW, texH);
					x0 = xy0 & 0xFFFF;
					y0 = xy0 >>> 16;
					x1 = (x0 + 1 < texW) ? x0 + 1 : ((texRepeatMask & (1 << unitIdx)) != 0 ? 0 : x0);
					y1 = (y0 + 1 < texH) ? y0 + 1 : ((texRepeatMask & (0x10 << unitIdx)) != 0 ? 0 : y0);
				}

				final int baseY0 = y0 * texW, baseY1 = y1 * texW;
				final int[] img = targetImage.image;
				final int c00 = img[baseY0 + x0];
				final int c10 = img[baseY0 + x1];
				final int c01 = img[baseY1 + x0];
				final int c11 = img[baseY1 + x1];

				// Fractional components
				final int fx = sFixed & 0xFF;
				final int fy = tFixed & 0xFF;
				final int mask = 0x00FF00FF;
				
				int rbTop = c00 & mask, agTop = (c00 >>> 8) & mask;
				int rbBot = c01 & mask, agBot = (c01 >>> 8) & mask;
				rbTop = (rbTop + ((((c10 & mask) - rbTop) * fx) >> 8)) & mask;
				agTop = (agTop + (((((c10 >>> 8) & mask) - agTop) * fx) >> 8)) & mask;
				rbBot = (rbBot + ((((c11 & mask) - rbBot) * fx) >> 8)) & mask;
				agBot = (agBot + (((((c11 >>> 8) & mask) - agBot) * fx) >> 8)) & mask;
				final int rb = (rbTop + (((rbBot - rbTop) * fy) >> 8)) & mask;
				final int ag = (agTop + (((agBot - agTop) * fy) >> 8)) & mask;

				return texBlenders[unitIdx].blend(pixel, (ag << 8) | rb, texBlendColors[unitIdx]);
			}
		};
	}
}
