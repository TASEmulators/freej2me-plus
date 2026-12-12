/*
 * MIT License
 * Copyright (c) 2026 Roman Lahin
 */

package com.mascotcapsule.micro3d.v3;

public class Rasterizer {

	static final int fp = 12, FP = 1 << fp;
	private static final int shadeFpShift = fp - 8;

	private Rasterizer() {
	}

	final static int blendPixel(int src, int dst, int mode) {
		switch(mode) {
			default:
				src = 0xff000000 | ((dst & src) + (((dst ^ src) >> 1) & 0x7F7F7F));
				return src;
			case 2: {
				{
					int tmp = (((dst + src - ((dst ^ src) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					src = 0xff000000 | (dst + src - tmp) | tmp;
				}
				return src;
			}
			case 3: {
				{
					int tmp = (((~dst + src - ((~dst ^ src) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					src = 0xff000000 | ((dst | tmp) - (src | tmp));
				}
				return src;
			}
		}
	}

	static void drawLine(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int x0, int y0, int x1, int y1,
			int color, int blendMode) {
		int dx = x1 - x0;
		if(dx < 0) dx = -dx;
		int dy = y1 - y0;
		if(dy < 0) dy = -dy;
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int err = dx - dy;
		while(true) {
			if(x0 >= clipX1 && x0 < clipX2 && y0 >= clipY1 && y0 < clipY2) {
				int tmpCol = color;
				int fbPos = y0 * fbWidth + x0;
				if(blendMode != 0)
					tmpCol = blendPixel(tmpCol, frameBuffer[fbPos], blendMode);
				frameBuffer[fbPos] = tmpCol;
			}
			if(x0 == x1 && y0 == y1) break;
			int e2 = 2 * err;
			if(e2 > -dy) {
				err -= dy;
				x0 += sx;
			}
			if(e2 < dx) {
				err += dx;
				y0 += sy;
			}
		}
	}
	//Possible defines: 
	// TEX (textured triangle) 
	// LIGHT (smooth lighting)
	// ENVMAP (environment mapping)
	//Textured triangles
	final static void fillTriangleAffineT(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int au, int av, int bu, int bv, int cu, int cv,
			Texture tex, boolean useColorKey,
			int shade,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;


		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;
			t = bu;
			bu = cu;
			cu = t;
			t = bv;
			bv = cv;
			cv = t;


		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;


		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		int shadeOffset = (shade >> (fp - 8)) & 0xff00;
		boolean fastPath = !useColorKey;
		fastPath &= ((shade >> fp) == 31 && tex.palette.length > 256) || (shade == 0 && tex.palette.length == 256);
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;
		final int du_start = (cu - au) / tempI;
		final int dv_start = (cv - av) / tempI;



		int dx_end = 0;
		int du_end = 0;
		int dv_end = 0;


		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;
			du_end = (bu - au) / tempI;
			dv_end = (bv - av) / tempI;



		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;
		int u_start = au + du_start * tempI;
		int v_start = av + dv_start * tempI;



		x_end = bx << fp;
		int u_end = bu;
		int v_end = bv;



		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;
		final int du = (u_start - u_end) / tempI;
		final int dv = (v_start - v_end) / tempI;



		x_end = x_start = ax << fp;
		u_end = u_start = au;
		v_end = v_start = av;



		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;
				int u;
				int v;


				int dx_left, dx_right;
				int du_left;
				int dv_left;


				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;
					u_start -= du_start * tempI;
					v_start -= dv_start * tempI;



					x_end -= dx_end * tempI;
					u_end -= du_end * tempI;
					v_end -= dv_end * tempI;



					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;
					u = u_start;
					v = v_start;
					du_left = du_start;
					dv_left = dv_start;






					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;
					u = u_end;
					v = v_end;
					du_left = du_end;
					dv_left = dv_end;






					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						if(fastPath) {
							fillTriangleAffineT_replaceFast(
									frameBuffer, fbWidth,
									clipX1, clipX2,
									y_start, y_end_draw,
									u, du_left, du, v, dv_left, dv,
									tex,
									x1, dx_left, x2, dx_right);
							break;
						} else {
							fillTriangleAffineT_replace(
									frameBuffer, fbWidth,
									clipX1, clipX2,
									y_start, y_end_draw,
									u, du_left, du, v, dv_left, dv,
									tex, useColorKey,
									shadeOffset,
									x1, dx_left, x2, dx_right);
							break;
						}
					case 1:
						fillTriangleAffineT_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineT_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineT_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;
			u_start = au + du_start * tempI;
			v_start = av + dv_start * tempI;



			x_end = bx << fp;
			u_end = bu;
			v_end = bv;



			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;
			du_end = (cu - bu) / tempI;
			dv_end = (cv - bv) / tempI;



			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineT_replaceFast(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.origPalette;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;



		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);



			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;



				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			//Slight speedup for most used functions
			while(x2 - x1 >= 6) {
				frameBuffer[x1] = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];
				u += du;
				v += dv;
				frameBuffer[x1 + 1] = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];
				u += du;
				v += dv;
				frameBuffer[x1 + 2] = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];
				u += du;
				v += dv;
				frameBuffer[x1 + 3] = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];
				u += du;
				v += dv;
				frameBuffer[x1 + 4] = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];
				u += du;
				v += dv;
				frameBuffer[x1 + 5] = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];
				u += du;
				v += dv;
				x1 += 6;
			}
			for(; x1 < x2;
					u += du, v += dv, x1++) {
				int color = texPal[texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask] & 0xFF];

				frameBuffer[x1] = color;
			}
		}
	}

	private final static void fillTriangleAffineT_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;



		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);



			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;



				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			//Slight speedup for most used functions
			while(x2 - x1 >= 6) {
				int texIdx = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx2 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx3 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx4 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx5 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx6 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				if(texIdx != colorKeyIdx) {
					frameBuffer[x1] = texPal[shadeOffset | (texIdx & 0xFF)];
				}
				if(texIdx2 != colorKeyIdx) {
					frameBuffer[x1 + 1] = texPal[shadeOffset | (texIdx2 & 0xFF)];
				}
				if(texIdx3 != colorKeyIdx) {
					frameBuffer[x1 + 2] = texPal[shadeOffset | (texIdx3 & 0xFF)];
				}
				if(texIdx4 != colorKeyIdx) {
					frameBuffer[x1 + 3] = texPal[shadeOffset | (texIdx4 & 0xFF)];
				}
				if(texIdx5 != colorKeyIdx) {
					frameBuffer[x1 + 4] = texPal[shadeOffset | (texIdx5 & 0xFF)];
				}
				if(texIdx6 != colorKeyIdx) {
					frameBuffer[x1 + 5] = texPal[shadeOffset | (texIdx6 & 0xFF)];
				}
				x1 += 6;
			}
			for(; x1 < x2;
					u += du, v += dv, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];

					frameBuffer[x1] = color;
				}
			}
		}
	}

	private final static void fillTriangleAffineT_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;



		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);



			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;



				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			//Slight speedup for most used functions
			while(x2 - x1 >= 6) {
				int texIdx = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx2 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx3 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx4 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx5 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx6 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				if(texIdx != colorKeyIdx) {
					texIdx = texPal[shadeOffset | (texIdx & 0xFF)];
					int dst = frameBuffer[x1];
					frameBuffer[x1] = 0xff000000 | ((dst & texIdx) + (((dst ^ texIdx) >> 1) & 0x7F7F7F));
				}
				if(texIdx2 != colorKeyIdx) {
					texIdx2 = texPal[shadeOffset | (texIdx2 & 0xFF)];
					int dst = frameBuffer[x1 + 1];
					frameBuffer[x1 + 1] = 0xff000000 | ((dst & texIdx2) + (((dst ^ texIdx2) >> 1) & 0x7F7F7F));
				}
				if(texIdx3 != colorKeyIdx) {
					texIdx3 = texPal[shadeOffset | (texIdx3 & 0xFF)];
					int dst = frameBuffer[x1 + 2];
					frameBuffer[x1 + 2] = 0xff000000 | ((dst & texIdx3) + (((dst ^ texIdx3) >> 1) & 0x7F7F7F));
				}
				if(texIdx4 != colorKeyIdx) {
					texIdx4 = texPal[shadeOffset | (texIdx4 & 0xFF)];
					int dst = frameBuffer[x1 + 3];
					frameBuffer[x1 + 3] = 0xff000000 | ((dst & texIdx4) + (((dst ^ texIdx4) >> 1) & 0x7F7F7F));
				}
				if(texIdx5 != colorKeyIdx) {
					texIdx5 = texPal[shadeOffset | (texIdx5 & 0xFF)];
					int dst = frameBuffer[x1 + 4];
					frameBuffer[x1 + 4] = 0xff000000 | ((dst & texIdx5) + (((dst ^ texIdx5) >> 1) & 0x7F7F7F));
				}
				if(texIdx6 != colorKeyIdx) {
					texIdx6 = texPal[shadeOffset | (texIdx6 & 0xFF)];
					int dst = frameBuffer[x1 + 5];
					frameBuffer[x1 + 5] = 0xff000000 | ((dst & texIdx6) + (((dst ^ texIdx6) >> 1) & 0x7F7F7F));
				}
				x1 += 6;
			}
			for(; x1 < x2;
					u += du, v += dv, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];

					int dst = frameBuffer[x1];
					frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
				}
			}
		}
	}

	private final static void fillTriangleAffineT_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;



		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);



			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;



				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			//Slight speedup for most used functions
			while(x2 - x1 >= 6) {
				int texIdx = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx2 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx3 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx4 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx5 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx6 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				if(texIdx != colorKeyIdx) {
					texIdx = texPal[shadeOffset | (texIdx & 0xFF)];
					int dst = frameBuffer[x1];
					{
						int tmp = (((dst + texIdx - ((dst ^ texIdx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | (dst + texIdx - tmp) | tmp;
					}
				}
				if(texIdx2 != colorKeyIdx) {
					texIdx2 = texPal[shadeOffset | (texIdx2 & 0xFF)];
					int dst = frameBuffer[x1 + 1];
					{
						int tmp = (((dst + texIdx2 - ((dst ^ texIdx2) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 1] = 0xff000000 | (dst + texIdx2 - tmp) | tmp;
					}
				}
				if(texIdx3 != colorKeyIdx) {
					texIdx3 = texPal[shadeOffset | (texIdx3 & 0xFF)];
					int dst = frameBuffer[x1 + 2];
					{
						int tmp = (((dst + texIdx3 - ((dst ^ texIdx3) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 2] = 0xff000000 | (dst + texIdx3 - tmp) | tmp;
					}
				}
				if(texIdx4 != colorKeyIdx) {
					texIdx4 = texPal[shadeOffset | (texIdx4 & 0xFF)];
					int dst = frameBuffer[x1 + 3];
					{
						int tmp = (((dst + texIdx4 - ((dst ^ texIdx4) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 3] = 0xff000000 | (dst + texIdx4 - tmp) | tmp;
					}
				}
				if(texIdx5 != colorKeyIdx) {
					texIdx5 = texPal[shadeOffset | (texIdx5 & 0xFF)];
					int dst = frameBuffer[x1 + 4];
					{
						int tmp = (((dst + texIdx5 - ((dst ^ texIdx5) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 4] = 0xff000000 | (dst + texIdx5 - tmp) | tmp;
					}
				}
				if(texIdx6 != colorKeyIdx) {
					texIdx6 = texPal[shadeOffset | (texIdx6 & 0xFF)];
					int dst = frameBuffer[x1 + 5];
					{
						int tmp = (((dst + texIdx6 - ((dst ^ texIdx6) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 5] = 0xff000000 | (dst + texIdx6 - tmp) | tmp;
					}
				}
				x1 += 6;
			}
			for(; x1 < x2;
					u += du, v += dv, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];

					int dst = frameBuffer[x1];
					{
						int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
					}
				}
			}
		}
	}

	private final static void fillTriangleAffineT_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;



		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);



			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;



				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			//Slight speedup for most used functions
			while(x2 - x1 >= 6) {
				int texIdx = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx2 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx3 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx4 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx5 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				int texIdx6 = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				u += du;
				v += dv;
				if(texIdx != colorKeyIdx) {
					texIdx = texPal[shadeOffset | (texIdx & 0xFF)];
					int dst = frameBuffer[x1];
					{
						int tmp = (((~dst + texIdx - ((~dst ^ texIdx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (texIdx | tmp));
					}
				}
				if(texIdx2 != colorKeyIdx) {
					texIdx2 = texPal[shadeOffset | (texIdx2 & 0xFF)];
					int dst = frameBuffer[x1 + 1];
					{
						int tmp = (((~dst + texIdx2 - ((~dst ^ texIdx2) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 1] = 0xff000000 | ((dst | tmp) - (texIdx2 | tmp));
					}
				}
				if(texIdx3 != colorKeyIdx) {
					texIdx3 = texPal[shadeOffset | (texIdx3 & 0xFF)];
					int dst = frameBuffer[x1 + 2];
					{
						int tmp = (((~dst + texIdx3 - ((~dst ^ texIdx3) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 2] = 0xff000000 | ((dst | tmp) - (texIdx3 | tmp));
					}
				}
				if(texIdx4 != colorKeyIdx) {
					texIdx4 = texPal[shadeOffset | (texIdx4 & 0xFF)];
					int dst = frameBuffer[x1 + 3];
					{
						int tmp = (((~dst + texIdx4 - ((~dst ^ texIdx4) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 3] = 0xff000000 | ((dst | tmp) - (texIdx4 | tmp));
					}
				}
				if(texIdx5 != colorKeyIdx) {
					texIdx5 = texPal[shadeOffset | (texIdx5 & 0xFF)];
					int dst = frameBuffer[x1 + 4];
					{
						int tmp = (((~dst + texIdx5 - ((~dst ^ texIdx5) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 4] = 0xff000000 | ((dst | tmp) - (texIdx5 | tmp));
					}
				}
				if(texIdx6 != colorKeyIdx) {
					texIdx6 = texPal[shadeOffset | (texIdx6 & 0xFF)];
					int dst = frameBuffer[x1 + 5];
					{
						int tmp = (((~dst + texIdx6 - ((~dst ^ texIdx6) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1 + 5] = 0xff000000 | ((dst | tmp) - (texIdx6 | tmp));
					}
				}
				x1 += 6;
			}
			for(; x1 < x2;
					u += du, v += dv, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];

					int dst = frameBuffer[x1];
					{
						int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
					}
				}
			}
		}
	}

	final static void fillTriangleAffineTL(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int au, int av, int bu, int bv, int cu, int cv,
			Texture tex, boolean useColorKey,
			int as, int bs, int cs,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;
			t = as;
			as = bs;
			bs = t;

		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;
			t = bu;
			bu = cu;
			cu = t;
			t = bv;
			bv = cv;
			cv = t;
			t = bs;
			bs = cs;
			cs = t;

		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;
			t = as;
			as = bs;
			bs = t;

		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;
		final int du_start = (cu - au) / tempI;
		final int dv_start = (cv - av) / tempI;
		final int ds_start = (cs - as) / tempI;


		int dx_end = 0;
		int du_end = 0;
		int dv_end = 0;
		int ds_end = 0;

		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;
			du_end = (bu - au) / tempI;
			dv_end = (bv - av) / tempI;
			ds_end = (bs - as) / tempI;


		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;
		int u_start = au + du_start * tempI;
		int v_start = av + dv_start * tempI;
		int s_start = as + ds_start * tempI;


		x_end = bx << fp;
		int u_end = bu;
		int v_end = bv;
		int s_end = bs;


		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;
		final int du = (u_start - u_end) / tempI;
		final int dv = (v_start - v_end) / tempI;
		final int ds = (s_start - s_end) / tempI;


		x_end = x_start = ax << fp;
		u_end = u_start = au;
		v_end = v_start = av;
		s_end = s_start = as;


		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;
				int u;
				int v;
				int s;

				int dx_left, dx_right;
				int du_left;
				int dv_left;
				int ds_left;

				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;
					u_start -= du_start * tempI;
					v_start -= dv_start * tempI;
					s_start -= ds_start * tempI;


					x_end -= dx_end * tempI;
					u_end -= du_end * tempI;
					v_end -= dv_end * tempI;
					s_end -= ds_end * tempI;


					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;
					u = u_start;
					v = v_start;
					du_left = du_start;
					dv_left = dv_start;
					s = s_start;
					ds_left = ds_start;




					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;
					u = u_end;
					v = v_end;
					du_left = du_end;
					dv_left = dv_end;
					s = s_end;
					ds_left = ds_end;




					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineTL_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineTL_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineTL_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineTL_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;
			u_start = au + du_start * tempI;
			v_start = av + dv_start * tempI;
			s_start = as + ds_start * tempI;


			x_end = bx << fp;
			u_end = bu;
			v_end = bv;
			s_end = bs;


			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;
			du_end = (cu - bu) / tempI;
			dv_end = (cv - bv) / tempI;
			ds_end = (cs - bs) / tempI;


			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineTL_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];

					frameBuffer[x1] = color;
				}
			}
		}
	}

	private final static void fillTriangleAffineTL_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];

					int dst = frameBuffer[x1];
					frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
				}
			}
		}
	}

	private final static void fillTriangleAffineTL_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];

					int dst = frameBuffer[x1];
					{
						int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
					}
				}
			}
		}
	}

	private final static void fillTriangleAffineTL_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];

					int dst = frameBuffer[x1];
					{
						int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
					}
				}
			}
		}
	}

	final static void fillTriangleAffineTE(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int au, int av, int bu, int bv, int cu, int cv,
			Texture tex, boolean useColorKey,
			int shade,
			int aeu, int aev, int beu, int bev, int ceu, int cev,
			Texture envMap,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;

			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;
			t = bu;
			bu = cu;
			cu = t;
			t = bv;
			bv = cv;
			cv = t;

			t = beu;
			beu = ceu;
			ceu = t;
			t = bev;
			bev = cev;
			cev = t;
		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;

			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		int shadeOffset = (shade >> (fp - 8)) & 0xff00;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;
		final int du_start = (cu - au) / tempI;
		final int dv_start = (cv - av) / tempI;

		final int deu_start = (ceu - aeu) / tempI;
		final int dev_start = (cev - aev) / tempI;
		int dx_end = 0;
		int du_end = 0;
		int dv_end = 0;

		int deu_end = 0;
		int dev_end = 0;
		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;
			du_end = (bu - au) / tempI;
			dv_end = (bv - av) / tempI;

			deu_end = (beu - aeu) / tempI;
			dev_end = (bev - aev) / tempI;
		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;
		int u_start = au + du_start * tempI;
		int v_start = av + dv_start * tempI;

		int eu_start = aeu + deu_start * tempI;
		int ev_start = aev + dev_start * tempI;
		x_end = bx << fp;
		int u_end = bu;
		int v_end = bv;

		int eu_end = beu;
		int ev_end = bev;
		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;
		final int du = (u_start - u_end) / tempI;
		final int dv = (v_start - v_end) / tempI;

		final int deu = (eu_start - eu_end) / tempI;
		final int dev = (ev_start - ev_end) / tempI;
		x_end = x_start = ax << fp;
		u_end = u_start = au;
		v_end = v_start = av;

		eu_end = eu_start = aeu;
		ev_end = ev_start = aev;
		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;
				int u;
				int v;

				int eu;
				int ev;
				int dx_left, dx_right;
				int du_left;
				int dv_left;

				int deu_left;
				int dev_left;
				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;
					u_start -= du_start * tempI;
					v_start -= dv_start * tempI;

					eu_start -= deu_start * tempI;
					ev_start -= dev_start * tempI;
					x_end -= dx_end * tempI;
					u_end -= du_end * tempI;
					v_end -= dv_end * tempI;

					eu_end -= deu_end * tempI;
					ev_end -= dev_end * tempI;
					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;
					u = u_start;
					v = v_start;
					du_left = du_start;
					dv_left = dv_start;


					eu = eu_start;
					ev = ev_start;
					deu_left = deu_start;
					dev_left = dev_start;
					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;
					u = u_end;
					v = v_end;
					du_left = du_end;
					dv_left = dv_end;


					eu = eu_end;
					ev = ev_end;
					deu_left = deu_end;
					dev_left = dev_end;
					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineTE_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineTE_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineTE_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineTE_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								shadeOffset,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;
			u_start = au + du_start * tempI;
			v_start = av + dv_start * tempI;

			eu_start = aeu + deu_start * tempI;
			ev_start = aev + dev_start * tempI;
			x_end = bx << fp;
			u_end = bu;
			v_end = bv;

			eu_end = beu;
			ev_end = bev;
			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;
			du_end = (cu - bu) / tempI;
			dv_end = (cv - bv) / tempI;

			deu_end = (ceu - beu) / tempI;
			dev_end = (cev - bev) / tempI;
			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineTE_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;

		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);

			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;

				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					frameBuffer[x1] = color;
				}
			}
		}
	}

	private final static void fillTriangleAffineTE_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;

		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);

			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;

				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					int dst = frameBuffer[x1];
					frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
				}
			}
		}
	}

	private final static void fillTriangleAffineTE_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;

		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);

			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;

				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					int dst = frameBuffer[x1];
					{
						int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
					}
				}
			}
		}
	}

	private final static void fillTriangleAffineTE_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int shadeOffset,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;

		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);

			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;

				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[shadeOffset | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					int dst = frameBuffer[x1];
					{
						int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
					}
				}
			}
		}
	}

	final static void fillTriangleAffineTLE(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int au, int av, int bu, int bv, int cu, int cv,
			Texture tex, boolean useColorKey,
			int as, int bs, int cs,
			int aeu, int aev, int beu, int bev, int ceu, int cev,
			Texture envMap,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;
			t = as;
			as = bs;
			bs = t;
			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;
			t = bu;
			bu = cu;
			cu = t;
			t = bv;
			bv = cv;
			cv = t;
			t = bs;
			bs = cs;
			cs = t;
			t = beu;
			beu = ceu;
			ceu = t;
			t = bev;
			bev = cev;
			cev = t;
		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;
			t = au;
			au = bu;
			bu = t;
			t = av;
			av = bv;
			bv = t;
			t = as;
			as = bs;
			bs = t;
			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;
		final int du_start = (cu - au) / tempI;
		final int dv_start = (cv - av) / tempI;
		final int ds_start = (cs - as) / tempI;
		final int deu_start = (ceu - aeu) / tempI;
		final int dev_start = (cev - aev) / tempI;
		int dx_end = 0;
		int du_end = 0;
		int dv_end = 0;
		int ds_end = 0;
		int deu_end = 0;
		int dev_end = 0;
		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;
			du_end = (bu - au) / tempI;
			dv_end = (bv - av) / tempI;
			ds_end = (bs - as) / tempI;
			deu_end = (beu - aeu) / tempI;
			dev_end = (bev - aev) / tempI;
		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;
		int u_start = au + du_start * tempI;
		int v_start = av + dv_start * tempI;
		int s_start = as + ds_start * tempI;
		int eu_start = aeu + deu_start * tempI;
		int ev_start = aev + dev_start * tempI;
		x_end = bx << fp;
		int u_end = bu;
		int v_end = bv;
		int s_end = bs;
		int eu_end = beu;
		int ev_end = bev;
		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;
		final int du = (u_start - u_end) / tempI;
		final int dv = (v_start - v_end) / tempI;
		final int ds = (s_start - s_end) / tempI;
		final int deu = (eu_start - eu_end) / tempI;
		final int dev = (ev_start - ev_end) / tempI;
		x_end = x_start = ax << fp;
		u_end = u_start = au;
		v_end = v_start = av;
		s_end = s_start = as;
		eu_end = eu_start = aeu;
		ev_end = ev_start = aev;
		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;
				int u;
				int v;
				int s;
				int eu;
				int ev;
				int dx_left, dx_right;
				int du_left;
				int dv_left;
				int ds_left;
				int deu_left;
				int dev_left;
				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;
					u_start -= du_start * tempI;
					v_start -= dv_start * tempI;
					s_start -= ds_start * tempI;
					eu_start -= deu_start * tempI;
					ev_start -= dev_start * tempI;
					x_end -= dx_end * tempI;
					u_end -= du_end * tempI;
					v_end -= dv_end * tempI;
					s_end -= ds_end * tempI;
					eu_end -= deu_end * tempI;
					ev_end -= dev_end * tempI;
					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;
					u = u_start;
					v = v_start;
					du_left = du_start;
					dv_left = dv_start;
					s = s_start;
					ds_left = ds_start;
					eu = eu_start;
					ev = ev_start;
					deu_left = deu_start;
					dev_left = dev_start;
					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;
					u = u_end;
					v = v_end;
					du_left = du_end;
					dv_left = dv_end;
					s = s_end;
					ds_left = ds_end;
					eu = eu_end;
					ev = ev_end;
					deu_left = deu_end;
					dev_left = dev_end;
					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineTLE_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineTLE_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineTLE_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineTLE_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								u, du_left, du, v, dv_left, dv,
								tex, useColorKey,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;
			u_start = au + du_start * tempI;
			v_start = av + dv_start * tempI;
			s_start = as + ds_start * tempI;
			eu_start = aeu + deu_start * tempI;
			ev_start = aev + dev_start * tempI;
			x_end = bx << fp;
			u_end = bu;
			v_end = bv;
			s_end = bs;
			eu_end = beu;
			ev_end = bev;
			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;
			du_end = (cu - bu) / tempI;
			dv_end = (cv - bv) / tempI;
			ds_end = (cs - bs) / tempI;
			deu_end = (ceu - beu) / tempI;
			dev_end = (cev - bev) / tempI;
			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineTLE_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					frameBuffer[x1] = color;
				}
			}
		}
	}

	private final static void fillTriangleAffineTLE_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					int dst = frameBuffer[x1];
					frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
				}
			}
		}
	}

	private final static void fillTriangleAffineTLE_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					int dst = frameBuffer[x1];
					{
						int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
					}
				}
			}
		}
	}

	private final static void fillTriangleAffineTLE_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int u_start, int du_start, int du, int v_start, int dv_start, int dv,
			Texture tex,
			boolean useColorKey,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texLenMask = texBitmap.length - 1;
		final int[] texPal = tex.palette;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if(tex.firstColorIsBlack) colorKeyIdx = 0;
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams
		if(du_start != 0) u_start += du_start > 0 ? 1 : -1;
		if(dv_start != 0) v_start += dv_start > 0 ? 1 : -1;
		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, u_start += du_start, v_start += dv_start, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));
			int u = u_start + ((du * tempI) >> fp);
			int v = v_start + ((dv * tempI) >> fp);
			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;
				u -= du * tempI;
				v -= dv * tempI;
				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					u += du, v += dv, s += ds, eu += deu, ev += dev, x1++) {
				int color = texBitmap[(((v >> fp) << texWBit) | (u >> fp)) & texLenMask];
				if(color != colorKeyIdx) {
					color = texPal[((s >> shadeFpShift) & 0x1f00) | (color & 0xFF)];
					int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
					if(envPx != 0) {
						int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						color = 0xff000000 | (color + envPx - tmp) | tmp;
					}
					int dst = frameBuffer[x1];
					{
						int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
						frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
					}
				}
			}
		}
	}
	//Color triangles
	final static void fillTriangleAffineC(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int polyColor,
			int shade,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;



		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;



		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;



		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		shade >>= fp;
		int colorRGB = 0xff000000;
		colorRGB |= (((polyColor & 0xff0000) * (shade + 1)) >> 5) & 0xff0000;
		colorRGB |= (((polyColor & 0x00ff00) * (shade + 1)) >> 5) & 0x00ff00;
		colorRGB |= (((polyColor & 0x0000ff) * (shade + 1)) >> 5) & 0x0000ff;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;





		int dx_end = 0;



		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;





		}
		int x_start, x_end;
		x_end = x_start = ax << fp;





		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;



				int dx_left, dx_right;



				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;





					x_end -= dx_end * tempI;





					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;










					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;










					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineC_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineC_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineC_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineC_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;





			x_end = bx << fp;





			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;





			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineC_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int x_start, int dx_start, int x_end, int dx_end) {
		//Corrected rounding to avoid texture seams





		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));





			if(x1 < clipX1) {
				tempI = x1 - clipX1;





				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					x1++) {
				int color = colorRGB;

				frameBuffer[x1] = color;
			}
		}
	}

	private final static void fillTriangleAffineC_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int x_start, int dx_start, int x_end, int dx_end) {
		//Corrected rounding to avoid texture seams





		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));





			if(x1 < clipX1) {
				tempI = x1 - clipX1;





				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					x1++) {
				int color = colorRGB;

				int dst = frameBuffer[x1];
				frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
			}
		}
	}

	private final static void fillTriangleAffineC_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int x_start, int dx_start, int x_end, int dx_end) {
		//Corrected rounding to avoid texture seams





		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));





			if(x1 < clipX1) {
				tempI = x1 - clipX1;





				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					x1++) {
				int color = colorRGB;

				int dst = frameBuffer[x1];
				{
					int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
				}
			}
		}
	}

	private final static void fillTriangleAffineC_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int x_start, int dx_start, int x_end, int dx_end) {
		//Corrected rounding to avoid texture seams





		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));





			if(x1 < clipX1) {
				tempI = x1 - clipX1;





				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					x1++) {
				int color = colorRGB;

				int dst = frameBuffer[x1];
				{
					int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
				}
			}
		}
	}

	final static void fillTriangleAffineCL(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int polyColor,
			int as, int bs, int cs,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;

			t = as;
			as = bs;
			bs = t;

		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;

			t = bs;
			bs = cs;
			cs = t;

		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;

			t = as;
			as = bs;
			bs = t;

		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		final int colorRB = polyColor & 0x00ff00ff;
		final int colorG = polyColor & 0x0000ff00;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;


		final int ds_start = (cs - as) / tempI;


		int dx_end = 0;

		int ds_end = 0;

		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;


			ds_end = (bs - as) / tempI;


		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;


		int s_start = as + ds_start * tempI;


		x_end = bx << fp;


		int s_end = bs;


		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;


		final int ds = (s_start - s_end) / tempI;


		x_end = x_start = ax << fp;


		s_end = s_start = as;


		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;

				int s;

				int dx_left, dx_right;

				int ds_left;

				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;


					s_start -= ds_start * tempI;


					x_end -= dx_end * tempI;


					s_end -= ds_end * tempI;


					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;




					s = s_start;
					ds_left = ds_start;




					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;




					s = s_end;
					ds_left = ds_end;




					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineCL_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineCL_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineCL_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineCL_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;


			s_start = as + ds_start * tempI;


			x_end = bx << fp;


			s_end = bs;


			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;


			ds_end = (cs - bs) / tempI;


			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineCL_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);

				frameBuffer[x1] = color;
			}
		}
	}

	private final static void fillTriangleAffineCL_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);

				int dst = frameBuffer[x1];
				frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
			}
		}
	}

	private final static void fillTriangleAffineCL_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);

				int dst = frameBuffer[x1];
				{
					int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
				}
			}
		}
	}

	private final static void fillTriangleAffineCL_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;


		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);


			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;


				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);

				int dst = frameBuffer[x1];
				{
					int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
				}
			}
		}
	}

	final static void fillTriangleAffineCE(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int polyColor,
			int shade,
			int aeu, int aev, int beu, int bev, int ceu, int cev,
			Texture envMap,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;


			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;


			t = beu;
			beu = ceu;
			ceu = t;
			t = bev;
			bev = cev;
			cev = t;
		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;


			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		shade >>= fp;
		int colorRGB = 0xff000000;
		colorRGB |= (((polyColor & 0xff0000) * (shade + 1)) >> 5) & 0xff0000;
		colorRGB |= (((polyColor & 0x00ff00) * (shade + 1)) >> 5) & 0x00ff00;
		colorRGB |= (((polyColor & 0x0000ff) * (shade + 1)) >> 5) & 0x0000ff;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;



		final int deu_start = (ceu - aeu) / tempI;
		final int dev_start = (cev - aev) / tempI;
		int dx_end = 0;


		int deu_end = 0;
		int dev_end = 0;
		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;



			deu_end = (beu - aeu) / tempI;
			dev_end = (bev - aev) / tempI;
		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;



		int eu_start = aeu + deu_start * tempI;
		int ev_start = aev + dev_start * tempI;
		x_end = bx << fp;



		int eu_end = beu;
		int ev_end = bev;
		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;



		final int deu = (eu_start - eu_end) / tempI;
		final int dev = (ev_start - ev_end) / tempI;
		x_end = x_start = ax << fp;



		eu_end = eu_start = aeu;
		ev_end = ev_start = aev;
		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;


				int eu;
				int ev;
				int dx_left, dx_right;


				int deu_left;
				int dev_left;
				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;



					eu_start -= deu_start * tempI;
					ev_start -= dev_start * tempI;
					x_end -= dx_end * tempI;



					eu_end -= deu_end * tempI;
					ev_end -= dev_end * tempI;
					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;






					eu = eu_start;
					ev = ev_start;
					deu_left = deu_start;
					dev_left = dev_start;
					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;






					eu = eu_end;
					ev = ev_end;
					deu_left = deu_end;
					dev_left = dev_end;
					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineCE_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineCE_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineCE_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineCE_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRGB,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;



			eu_start = aeu + deu_start * tempI;
			ev_start = aev + dev_start * tempI;
			x_end = bx << fp;



			eu_end = beu;
			ev_end = bev;
			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;



			deu_end = (ceu - beu) / tempI;
			dev_end = (cev - bev) / tempI;
			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineCE_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams



		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));



			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;



				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					eu += deu, ev += dev, x1++) {
				int color = colorRGB;
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				frameBuffer[x1] = color;
			}
		}
	}

	private final static void fillTriangleAffineCE_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams



		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));



			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;



				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					eu += deu, ev += dev, x1++) {
				int color = colorRGB;
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				int dst = frameBuffer[x1];
				frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
			}
		}
	}

	private final static void fillTriangleAffineCE_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams



		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));



			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;



				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					eu += deu, ev += dev, x1++) {
				int color = colorRGB;
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				int dst = frameBuffer[x1];
				{
					int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
				}
			}
		}
	}

	private final static void fillTriangleAffineCE_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRGB,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		//Corrected rounding to avoid texture seams



		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));



			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;



				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					eu += deu, ev += dev, x1++) {
				int color = colorRGB;
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				int dst = frameBuffer[x1];
				{
					int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
				}
			}
		}
	}

	final static void fillTriangleAffineCLE(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay,
			int bx, int by,
			int cx, int cy,
			int polyColor,
			int as, int bs, int cs,
			int aeu, int aev, int beu, int bev, int ceu, int cev,
			Texture envMap,
			int blendMode) {
		//Sorting vertices
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;

			t = as;
			as = bs;
			bs = t;
			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(by > cy) {
			int t = bx;
			bx = cx;
			cx = t;
			t = by;
			by = cy;
			cy = t;

			t = bs;
			bs = cs;
			cs = t;
			t = beu;
			beu = ceu;
			ceu = t;
			t = bev;
			bev = cev;
			cev = t;
		}
		if(ay > by) {
			int t = ax;
			ax = bx;
			bx = t;
			t = ay;
			ay = by;
			by = t;

			t = as;
			as = bs;
			bs = t;
			t = aeu;
			aeu = beu;
			beu = t;
			t = aev;
			aev = bev;
			bev = t;
		}
		if(cy == ay) return;
		if(cy <= clipY1 || ay >= clipY2) return;
		final int colorRB = polyColor & 0x00ff00ff;
		final int colorG = polyColor & 0x0000ff00;
		int tempI = cy - ay;
		final int dx_start = ((cx - ax) << fp) / tempI;


		final int ds_start = (cs - as) / tempI;
		final int deu_start = (ceu - aeu) / tempI;
		final int dev_start = (cev - aev) / tempI;
		int dx_end = 0;

		int ds_end = 0;
		int deu_end = 0;
		int dev_end = 0;
		if(by != ay) {
			tempI = by - ay;
			dx_end = ((bx - ax) << fp) / tempI;


			ds_end = (bs - as) / tempI;
			deu_end = (beu - aeu) / tempI;
			dev_end = (bev - aev) / tempI;
		}
		int x_start, x_end;
		//Calculate scanline derivatives
		tempI = by - ay;
		x_start = (ax << fp) + dx_start * tempI;


		int s_start = as + ds_start * tempI;
		int eu_start = aeu + deu_start * tempI;
		int ev_start = aev + dev_start * tempI;
		x_end = bx << fp;


		int s_end = bs;
		int eu_end = beu;
		int ev_end = bev;
		tempI = (x_start - x_end) >> fp;
		//Symmetric ceil
		if(tempI < 0) tempI--;
		else tempI++;


		final int ds = (s_start - s_end) / tempI;
		final int deu = (eu_start - eu_end) / tempI;
		final int dev = (ev_start - ev_end) / tempI;
		x_end = x_start = ax << fp;


		s_end = s_start = as;
		eu_end = eu_start = aeu;
		ev_end = ev_start = aev;
		int y_start = ay;
		int y_end = by;
		for(int i = 0; i < 2; i++) {
			if(y_end > clipY1) {
				int x1, x2;

				int s;
				int eu;
				int ev;
				int dx_left, dx_right;

				int ds_left;
				int deu_left;
				int dev_left;
				if(y_start < clipY1) {
					tempI = y_start - clipY1;
					x_start -= dx_start * tempI;


					s_start -= ds_start * tempI;
					eu_start -= deu_start * tempI;
					ev_start -= dev_start * tempI;
					x_end -= dx_end * tempI;


					s_end -= ds_end * tempI;
					eu_end -= deu_end * tempI;
					ev_end -= dev_end * tempI;
					y_start = clipY1;
				}
				if(x_start < x_end || (x_start == x_end && dx_start < dx_end)) {
					x1 = x_start;
					dx_left = dx_start;




					s = s_start;
					ds_left = ds_start;
					eu = eu_start;
					ev = ev_start;
					deu_left = deu_start;
					dev_left = dev_start;
					x2 = x_end;
					dx_right = dx_end;
				} else {
					x1 = x_end;
					dx_left = dx_end;




					s = s_end;
					ds_left = ds_end;
					eu = eu_end;
					ev = ev_end;
					deu_left = deu_end;
					dev_left = dev_end;
					x2 = x_start;
					dx_right = dx_start;
				}
				final int y_end_draw = y_end < clipY2 ? y_end : clipY2;
				switch(blendMode) {
					default:
						fillTriangleAffineCLE_replace(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 1:
						fillTriangleAffineCLE_half(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 2:
						fillTriangleAffineCLE_add(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
					case 3:
						fillTriangleAffineCLE_sub(
								frameBuffer, fbWidth,
								clipX1, clipX2,
								y_start, y_end_draw,
								colorRB, colorG,
								s, ds_left, ds,
								eu, deu_left, deu, ev, dev_left, dev,
								envMap,
								x1, dx_left, x2, dx_right);
						break;
				}
			}
			if(i == 1) return;
			if(by >= clipY2) return;
			if(cy == by) return;
			tempI = by - ay;
			x_start = (ax << fp) + dx_start * tempI;


			s_start = as + ds_start * tempI;
			eu_start = aeu + deu_start * tempI;
			ev_start = aev + dev_start * tempI;
			x_end = bx << fp;


			s_end = bs;
			eu_end = beu;
			ev_end = bev;
			tempI = cy - by;
			dx_end = ((cx - bx) << fp) / tempI;


			ds_end = (cs - bs) / tempI;
			deu_end = (ceu - beu) / tempI;
			dev_end = (cev - bev) / tempI;
			y_start = by;
			y_end = cy;
		}
	}

	private final static void fillTriangleAffineCLE_replace(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, eu += deu, ev += dev, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				frameBuffer[x1] = color;
			}
		}
	}

	private final static void fillTriangleAffineCLE_half(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, eu += deu, ev += dev, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				int dst = frameBuffer[x1];
				frameBuffer[x1] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
			}
		}
	}

	private final static void fillTriangleAffineCLE_add(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, eu += deu, ev += dev, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				int dst = frameBuffer[x1];
				{
					int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | (dst + color - tmp) | tmp;
				}
			}
		}
	}

	private final static void fillTriangleAffineCLE_sub(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipX2,
			int y_start, int y_end,
			int colorRB, int colorG,
			int s_start, int ds_start, int ds,
			int eu_start, int deu_start, int deu, int ev_start, int dev_start, int dev,
			Texture envMap,
			int x_start, int dx_start, int x_end, int dx_end) {
		final int[] envTexBitmap = envMap.envmapData;
		final int envTexWBit = envMap.widthBit;
		final int envTexLenMask = envTexBitmap.length - 1;
		final int rbMask = 0x00ff00ff << 5;
		final int gMask = 0x0000ff00 << 5;
		//Corrected rounding to avoid texture seams


		if(ds_start != 0) s_start += ds_start > 0 ? 1 : -1;
		if(deu_start != 0) eu_start += deu_start > 0 ? 1 : -1;
		if(dev_start != 0) ev_start += dev_start > 0 ? 1 : -1;
		y_start *= fbWidth;
		y_end *= fbWidth;
		for(; y_start < y_end;
				y_start += fbWidth, s_start += ds_start, eu_start += deu_start, ev_start += dev_start, x_start += dx_start, x_end += dx_end) {
			int x1 = x_start >> fp;
			int x2 = x_end >> fp;
			//Subpixel precision, ceil rounding
			int tempI = FP - (x_start & (FP - 1));


			int s = s_start + ((ds * tempI) >> fp);
			int eu = eu_start + ((deu * tempI) >> fp);
			int ev = ev_start + ((dev * tempI) >> fp);
			if(x1 < clipX1) {
				tempI = x1 - clipX1;


				s -= ds * tempI;
				eu -= deu * tempI;
				ev -= dev * tempI;
				x1 = clipX1;
			}
			if(x2 > clipX2) x2 = clipX2;
			x1 += y_start;
			x2 += y_start;
			for(; x1 < x2;
					s += ds, eu += deu, ev += dev, x1++) {
				int shadeLevel = s >> fp;
				int color = 0xff000000 | ((((colorRB * shadeLevel) & rbMask) | ((colorG * shadeLevel) & gMask)) >> 5);
				int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | (eu >> fp)) & envTexLenMask];
				if(envPx != 0) {
					int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					color = 0xff000000 | (color + envPx - tmp) | tmp;
				}
				int dst = frameBuffer[x1];
				{
					int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
					frameBuffer[x1] = 0xff000000 | ((dst | tmp) - (color | tmp));
				}
			}
		}
	}

	final static boolean fillTrianglePerspective(
			int[] frameBuffer, int fbWidth,
			int clipX1, int clipY1, int clipX2, int clipY2,
			int ax, int ay, int az,
			int bx, int by, int bz,
			int cx, int cy, int cz,
			int au, int av, int bu, int bv, int cu, int cv,
			Texture tex, boolean useColorKey,
			boolean smoothLight, int as, int bs, int cs,
			int aeu, int aev, int beu, int bev, int ceu, int cev,
			Texture envMap,
			int blendMode) {
		int t;
		if (ay > by) {
			t = ax; ax = bx; bx = t;
			t = ay; ay = by; by = t;
			t = az; az = bz; bz = t;
			t = au; au = bu; bu = t;
			t = av; av = bv; bv = t;
			if (smoothLight) { t = as; as = bs; bs = t; }
			if (envMap != null) { t = aeu; aeu = beu; beu = t; t = aev; aev = bev; bev = t; }
		}
		if (by > cy) {
			t = bx; bx = cx; cx = t;
			t = by; by = cy; cy = t;
			t = bz; bz = cz; cz = t;
			t = bu; bu = cu; cu = t;
			t = bv; bv = cv; cv = t;
			if (smoothLight) { t = bs; bs = cs; cs = t; }
			if (envMap != null) { t = beu; beu = ceu; ceu = t; t = bev; bev = cev; cev = t; }
		}
		if (ay > by) {
			t = ax; ax = bx; bx = t;
			t = ay; ay = by; by = t;
			t = az; az = bz; bz = t;
			t = au; au = bu; bu = t;
			t = av; av = bv; bv = t;
			if (smoothLight) { t = as; as = bs; bs = t; }
			if (envMap != null) { t = aeu; aeu = beu; beu = t; t = aev; aev = bev; bev = t; }
		}

		if (cy == ay || cy <= clipY1 || ay >= clipY2) return true;

		final long denom = (long) (bx - cx) * (ay - cy) - (long) (ax - cx) * (by - cy);
		if (denom == 0) return false;

		final int minU = au < bu ? (au < cu ? au : cu) : (bu < cu ? bu : cu);
		final int maxU = au > bu ? (au > cu ? au : cu) : (bu > cu ? bu : cu);
		final int minV = av < bv ? (av < cv ? av : cv) : (bv < cv ? bv : cv);
		final int maxV = av > bv ? (av > cv ? av : cv) : (bv > cv ? bv : cv);

		final double invDenom = 1.0 / (double) denom;
		final double dyAC = ay - cy, dyBC = by - cy;
		final double dxBC = bx - cx, dxAC = ax - cx;

		final double aw = 1.0 / (double) az, bw = 1.0 / (double) bz, cw = 1.0 / (double) cz;
		final double auz = au * aw, buz = bu * bw, cuz = cu * cw;
		final double avz = av * aw, bvz = bv * bw, cvz = cv * cw;

		final double dw_dx  = ((bw - cw)   * dyAC - (aw - cw)   * dyBC) * invDenom;
		final double dw_dy  = ((aw - cw)   * dxBC - (bw - cw)   * dxAC) * invDenom;
		final double duz_dx = ((buz - cuz) * dyAC - (auz - cuz) * dyBC) * invDenom;
		final double duz_dy = ((auz - cuz) * dxBC - (buz - cuz) * dxAC) * invDenom;
		final double dvz_dx = ((bvz - cvz) * dyAC - (avz - cvz) * dyBC) * invDenom;
		final double dvz_dy = ((avz - cvz) * dxBC - (bvz - cvz) * dxAC) * invDenom;

		final double dw_dx8  = dw_dx * 8.0;
		final double duz_dx8 = duz_dx * 8.0;
		final double dvz_dx8 = dvz_dx * 8.0;

		double dsz_dx = 0.0, dsz_dy = 0.0, dsz_dx8 = 0.0, asz = 0.0;
		int minS = as, maxS = as;
		if (smoothLight) {
			asz = as * aw;
			final double bsz = bs * bw, csz = cs * cw;
			dsz_dx = ((bsz - csz) * dyAC - (asz - csz) * dyBC) * invDenom;
			dsz_dy = ((asz - csz) * dxBC - (bsz - csz) * dxAC) * invDenom;
			dsz_dx8 = dsz_dx * 8.0;
			minS = as < bs ? (as < cs ? as : cs) : (bs < cs ? bs : cs);
			maxS = as > bs ? (as > cs ? as : cs) : (bs > cs ? bs : cs);
			if (minS < 0) minS = 0;
			if (maxS > (31 << fp)) maxS = (31 << fp);
		}

		final boolean hasEnv = (envMap != null);
		double deuz_dx = 0.0, deuz_dy = 0.0, deuz_dx8 = 0.0, aeuz = 0.0;
		double devz_dx = 0.0, devz_dy = 0.0, devz_dx8 = 0.0, aevz = 0.0;
		int minEU = 0, maxEU = 0, minEV = 0, maxEV = 0;
		int[] envTexBitmap = null;
		int envTexWBit = 0, envTexWMask = 0, envTexLenMask = 0;
		if (hasEnv) {
			aeuz = aeu * aw; aevz = aev * aw;
			final double beuz = beu * bw, ceuz = ceu * cw;
			final double bevz = bev * bw, cevz = cev * cw;
			deuz_dx = ((beuz - ceuz) * dyAC - (aeuz - ceuz) * dyBC) * invDenom;
			deuz_dy = ((aeuz - ceuz) * dxBC - (beuz - ceuz) * dxAC) * invDenom;
			devz_dx = ((bevz - cevz) * dyAC - (aevz - cevz) * dyBC) * invDenom;
			devz_dy = ((aevz - cevz) * dxBC - (bevz - cevz) * dxAC) * invDenom;
			deuz_dx8 = deuz_dx * 8.0;
			devz_dx8 = devz_dx * 8.0;
			minEU = aeu < beu ? (aeu < ceu ? aeu : ceu) : (beu < ceu ? beu : ceu);
			maxEU = aeu > beu ? (aeu > ceu ? aeu : ceu) : (beu > ceu ? beu : ceu);
			minEV = aev < bev ? (aev < cev ? aev : cev) : (bev < cev ? bev : cev);
			maxEV = aev > bev ? (aev > cev ? aev : cev) : (bev > cev ? bev : cev);
			envTexBitmap = envMap.envmapData;
			envTexWBit = envMap.widthBit;
			envTexWMask = (1 << envTexWBit) - 1;
			envTexLenMask = envTexBitmap.length - 1;
		}

		final byte[] texBitmap = tex.bitmapData;
		final int texWBit = tex.widthBit;
		final int texWMask = (1 << texWBit) - 1;
		final int texLenMask = texBitmap.length - 1;

		final boolean fastReplace = !smoothLight && !hasEnv && blendMode == 0 && !useColorKey
				&& (((as >> fp) == 31 && tex.palette.length > 256) || (as == 0 && tex.palette.length == 256));
		final int[] texPal = fastReplace ? tex.origPalette : tex.palette;
		final int flatShadeOffset = (as >> shadeFpShift) & 0x1f00;
		int colorKeyIdx = useColorKey ? 0 : 256;
		if ((blendMode == 2 || blendMode == 3) && !hasEnv && tex.firstColorIsBlack) colorKeyIdx = 0;

		final int dx_start = ((cx - ax) << fp) / (cy - ay);
		int dx_end = (by != ay) ? (((bx - ax) << fp) / (by - ay)) : 0;

		int x_start = ax << fp;
		int x_end = x_start;
		int y_start = ay;
		int y_end = by;

		for (int half = 0; half < 2; half++) {
			if (y_end > y_start && y_end > clipY1) {
				int xs = x_start;
				int xe = x_end;
				int ys = y_start;

				if (ys < clipY1) {
					int skip = clipY1 - ys;
					xs += dx_start * skip;
					xe += dx_end * skip;
					ys = clipY1;
				}

				int xLeft, dxLeft, xRight, dxRight;
				if (xs < xe || (xs == xe && dx_start < dx_end)) {
					xLeft = xs; dxLeft = dx_start;
					xRight = xe; dxRight = dx_end;
				} else {
					xLeft = xe; dxLeft = dx_end;
					xRight = xs; dxRight = dx_start;
				}

				final int ye = y_end < clipY2 ? y_end : clipY2;
				int rowOffset = ys * fbWidth;

				for (int y = ys; y < ye; y++, rowOffset += fbWidth, xLeft += dxLeft, xRight += dxRight) {
					int px1 = xLeft >> fp;
					int px2 = xRight >> fp;
					if (px1 < clipX1) px1 = clipX1;
					if (px2 > clipX2) px2 = clipX2;
					if (px1 >= px2) continue;

					final double dy = (double) (y - ay);
					final double dx = (double) (px1 - ax);

					double w0  = aw  + dx * dw_dx  + dy * dw_dy;
					double uz0 = auz + dx * duz_dx + dy * duz_dy;
					double vz0 = avz + dx * dvz_dx + dy * dvz_dy;

					double invW = w0 > 1e-9 ? (1.0 / w0) : 1e9;
					int u0 = (int) (uz0 * invW);
					int v0 = (int) (vz0 * invW);
					if (u0 < minU) u0 = minU; else if (u0 > maxU) u0 = maxU;
					if (v0 < minV) v0 = minV; else if (v0 > maxV) v0 = maxV;

					int fbIdx = rowOffset + px1;
					int count = px2 - px1;

					if (fastReplace) {
						while (count >= 8) {
							w0  += dw_dx8;
							uz0 += duz_dx8;
							vz0 += dvz_dx8;
							invW = w0 > 1e-9 ? (1.0 / w0) : 1e9;
							int u1 = (int) (uz0 * invW);
							int v1 = (int) (vz0 * invW);
							if (u1 < minU) u1 = minU; else if (u1 > maxU) u1 = maxU;
							if (v1 < minV) v1 = minV; else if (v1 > maxV) v1 = maxV;

							int u = u0, v = v0;
							final int du = (u1 - u0) >> 3;
							final int dv = (v1 - v0) >> 3;

							frameBuffer[fbIdx    ] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 1] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 2] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 3] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 4] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 5] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 6] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF]; u += du; v += dv;
							frameBuffer[fbIdx + 7] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF];

							u0 = u1;
							v0 = v1;
							fbIdx += 8;
							count -= 8;
						}
						if (count > 0) {
							int du = 0, dv = 0;
							if (count > 1) {
								w0  += count * dw_dx;
								uz0 += count * duz_dx;
								vz0 += count * dvz_dx;
								invW = w0 > 1e-9 ? (1.0 / w0) : 1e9;
								int u1 = (int) (uz0 * invW);
								int v1 = (int) (vz0 * invW);
								if (u1 < minU) u1 = minU; else if (u1 > maxU) u1 = maxU;
								if (v1 < minV) v1 = minV; else if (v1 > maxV) v1 = maxV;
								du = (u1 - u0) / count;
								dv = (v1 - v0) / count;
							}
							int u = u0, v = v0;
							for (; count > 0; count--, fbIdx++, u += du, v += dv) {
								frameBuffer[fbIdx] = texPal[texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask] & 0xFF];
							}
						}
					} else {
						double sz0 = smoothLight ? (asz + dx * dsz_dx + dy * dsz_dy) : 0.0;
						int s0 = 0;
						if (smoothLight) {
							s0 = (int) (sz0 * invW);
							if (s0 < minS) s0 = minS; else if (s0 > maxS) s0 = maxS;
						}
						double euz0 = hasEnv ? (aeuz + dx * deuz_dx + dy * deuz_dy) : 0.0;
						double evz0 = hasEnv ? (aevz + dx * devz_dx + dy * devz_dy) : 0.0;
						int eu0 = 0, ev0 = 0;
						if (hasEnv) {
							eu0 = (int) (euz0 * invW);
							ev0 = (int) (evz0 * invW);
							if (eu0 < minEU) eu0 = minEU; else if (eu0 > maxEU) eu0 = maxEU;
							if (ev0 < minEV) ev0 = minEV; else if (ev0 > maxEV) ev0 = maxEV;
						}

						// Perspective correction matches M3G's "High" setting: 8-pixel-wide spans.
						// Remains fast, and also retains MCV3's PS1-esque look.
						while (count > 0) {
							final int span = count >= 8 ? 8 : count;
							int u1 = u0, v1 = v0, du = 0, dv = 0;
							int s1 = s0, ds = 0;
							int eu1 = eu0, ev1 = ev0, deu = 0, dev = 0;
							if (span == 8) {
								w0  += dw_dx8;
								uz0 += duz_dx8;
								vz0 += dvz_dx8;
								invW = w0 > 1e-9 ? (1.0 / w0) : 1e9;
								u1 = (int) (uz0 * invW);
								v1 = (int) (vz0 * invW);
								if (u1 < minU) u1 = minU; else if (u1 > maxU) u1 = maxU;
								if (v1 < minV) v1 = minV; else if (v1 > maxV) v1 = maxV;
								du = (u1 - u0) >> 3;
								dv = (v1 - v0) >> 3;
								if (smoothLight) {
									sz0 += dsz_dx8;
									s1 = (int) (sz0 * invW);
									if (s1 < minS) s1 = minS; else if (s1 > maxS) s1 = maxS;
									ds = (s1 - s0) >> 3;
								}
								if (hasEnv) {
									euz0 += deuz_dx8;
									evz0 += devz_dx8;
									eu1 = (int) (euz0 * invW);
									ev1 = (int) (evz0 * invW);
									if (eu1 < minEU) eu1 = minEU; else if (eu1 > maxEU) eu1 = maxEU;
									if (ev1 < minEV) ev1 = minEV; else if (ev1 > maxEV) ev1 = maxEV;
									deu = (eu1 - eu0) >> 3;
									dev = (ev1 - ev0) >> 3;
								}
							} else if (span > 1) {
								w0  += span * dw_dx;
								uz0 += span * duz_dx;
								vz0 += span * dvz_dx;
								invW = w0 > 1e-9 ? (1.0 / w0) : 1e9;
								u1 = (int) (uz0 * invW);
								v1 = (int) (vz0 * invW);
								if (u1 < minU) u1 = minU; else if (u1 > maxU) u1 = maxU;
								if (v1 < minV) v1 = minV; else if (v1 > maxV) v1 = maxV;
								du = (u1 - u0) / span;
								dv = (v1 - v0) / span;
								if (smoothLight) {
									sz0 += span * dsz_dx;
									s1 = (int) (sz0 * invW);
									if (s1 < minS) s1 = minS; else if (s1 > maxS) s1 = maxS;
									ds = (s1 - s0) / span;
								}
								if (hasEnv) {
									euz0 += span * deuz_dx;
									evz0 += span * devz_dx;
									eu1 = (int) (euz0 * invW);
									ev1 = (int) (evz0 * invW);
									if (eu1 < minEU) eu1 = minEU; else if (eu1 > maxEU) eu1 = maxEU;
									if (ev1 < minEV) ev1 = minEV; else if (ev1 > maxEV) ev1 = maxEV;
									deu = (eu1 - eu0) / span;
									dev = (ev1 - ev0) / span;
								}
							}

							int u = u0, v = v0, s = s0, eu = eu0, ev = ev0;
							for (int k = 0; k < span; k++, fbIdx++, u += du, v += dv, s += ds, eu += deu, ev += dev) {
								int color = texBitmap[(((v >> fp) << texWBit) | ((u >> fp) & texWMask)) & texLenMask];
								if (color != colorKeyIdx) {
									int shadeBits = smoothLight ? ((s >> shadeFpShift) & 0x1f00) : flatShadeOffset;
									color = texPal[shadeBits | (color & 0xFF)];

									if (hasEnv) {
										int envPx = envTexBitmap[(((ev >> fp) << envTexWBit) | ((eu >> fp) & envTexWMask)) & envTexLenMask];
										if (envPx != 0) {
											int tmp = (((color + envPx - ((color ^ envPx) & 0x01010101)) >> 8) & 0x010101) * 0xff;
											color = 0xff000000 | (color + envPx - tmp) | tmp;
										}
									}

									switch (blendMode) {
										default:
											frameBuffer[fbIdx] = color;
											break;
										case 1: {
											int dst = frameBuffer[fbIdx];
											frameBuffer[fbIdx] = 0xff000000 | ((dst & color) + (((dst ^ color) >> 1) & 0x7F7F7F));
											break;
										}
										case 2: {
											int dst = frameBuffer[fbIdx];
											int tmp = (((dst + color - ((dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
											frameBuffer[fbIdx] = 0xff000000 | (dst + color - tmp) | tmp;
											break;
										}
										case 3: {
											int dst = frameBuffer[fbIdx];
											int tmp = (((~dst + color - ((~dst ^ color) & 0x01010101)) >> 8) & 0x010101) * 0xff;
											frameBuffer[fbIdx] = 0xff000000 | ((dst | tmp) - (color | tmp));
											break;
										}
									}
								}
							}

							u0 = u1;
							v0 = v1;
							s0 = s1;
							eu0 = eu1;
							ev0 = ev1;
							count -= span;
						}
					}
				}
			}

			if (half == 1 || by >= clipY2 || cy == by) break;

			x_start = (ax << fp) + dx_start * (by - ay);
			x_end = bx << fp;
			dx_end = ((cx - bx) << fp) / (cy - by);
			y_start = by;
			y_end = cy;
		}

		return true;
	}
}
