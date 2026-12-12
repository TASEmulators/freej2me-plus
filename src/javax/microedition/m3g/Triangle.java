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

import java.util.ArrayList;

final class Triangle
{
	// 1.0f / 255.0f, to prevent a bunch of divisions in lighting calculations
	private static final float INVDIV = 0.003921569f;

	// Temporary buffer for normals and lighting calculations
	private static final float[] N_EYE = new float[4];
	private static final float[] V_EYE = new float[4];
	private static final float[] L_MAT = new float[16];

	// Temporary buffer for input and output vertices/texCoords/vertex colors.
	private static final int[] inC = new int[3];
	private static final int[] outC = new int[4];
	private static final float[] outV = new float[16];
	private static final float[][] outT = new float[Graphics3D.NUM_TEXTURE_UNITS][8];

	// Temporary variables for lighting calculations.
	private static int matAmbient, matDiffuse, matSpecular, matEmissive, lightAlpha;
	private static float shininess, maR, mdR, msR, meR, maG, mdG, msG, meG, maB, mdB, msB, meB;

	// Output array of triangles. Allows us to reuse the memory block allocated for triangle
	// data without needing to GC it every render pass (it'll still reallocate if the triangle count increases)
	private static Triangle[] result;

	boolean hasVertexColors;

	// These are for AntiAliasing. Since we use Edge AA (Wu's algorithm), it
	// can be optimized by checking against shared edges to not antialias those
	// at all.
	boolean edgeABBoundary = false;
	boolean edgeBCBoundary = false;
	boolean edgeCABoundary = false;

	// Nuking the prior getter setup, these are now readily accessible.
	int colorA, colorB, colorC;
	float xA, yA, zA, iwA;
	float xB, yB, zB, iwB;
	float xC, yC, zC, iwC;
	// UV data array (Sa, Ta, Sb, Tb, Sc, Tc).
	float[] uv;

	// Used for sorting triangles front-to-back
	private float sortZ;

	public static final Triangle[] fromVertAndTris(
		// Position and texture vertex data
		float[] vert, float[][] texc, float[] viewport,
		// Material and shading
		Material material, int shadingMode, boolean twoSide, boolean localCameraLight,
		// Normal data
		float[] eyePos, VertexArray vertNorms, Transform normalMatrix,
		// Lights
		ArrayList<Light> lights, float[] lightEyePos, float[] lightEyeDir, int curScope,
		// IndexArray, clipping, winding order and perspectiveCorrection
		int[] tris, int[] renderableTriangles, int cullingMode, VertexBuffer vertices,
		boolean polygonClockwise, boolean perspectiveCorrect, boolean hasAA)
	{
		renderableTriangles[0] = 0;
		final int totalTris = tris.length / 3;
		final int units = Graphics3D.ACTIVE_TEXTURE_UNITS;
		final float scaleX = viewport[0], scaleY = viewport[5], scaleZ = viewport[10];
		final float addX = viewport[3], addY = viewport[7], addZ = viewport[11];
		// Is the app using lights? Set up to calculate per-vertex lighting.
		boolean hasLighting = (vertNorms != null && material != null &&
			lights != null && !lights.isEmpty());
		VertexArray colorArray = vertices.getColors();
		boolean hasColors = hasLighting || (colorArray != null);

		// Only allocate a new triangle array if it doesn't exist, or cannot fit the incoming mesh.
		// Near-plane clipping can split a crossing triangle into two, hence the `* 2`, as
		// the worst case here is a single triangle that takes the whole screen and is clipped to 2.
		if(Triangle.result == null || totalTris * 2 > Triangle.result.length)
		{
			// Let's start off by copying the references of the old array to the
			// new one. Saves having to reallocate all objects again whenever
			// the size increases, as we can just reuse the same references.
			final int oldLen = (Triangle.result == null) ? 0 : Triangle.result.length;

			Triangle[] newRef = new Triangle[totalTris * 2];
			if (oldLen > 0) { System.arraycopy(Triangle.result, 0, newRef, 0, oldLen); }

			Triangle.result = newRef;
		}

		// These can be set only once for the entire mesh, as the material
		// applies to all of it. If Vertex Color Tracking is enabled, each
		// vertex's color will override these anyway.
		if(hasLighting)
		{
			// Cache the normal matrix into a local reference.
			normalMatrix.get(L_MAT);
			
			// Material Colors
			matAmbient  = material.getColor(Material.AMBIENT);
			matDiffuse  = material.getColor(Material.DIFFUSE);
			matSpecular = material.getColor(Material.SPECULAR);
			matEmissive = material.getColor(Material.EMISSIVE);
			shininess = material.getShininess();

			maR = ((matAmbient >> 16) & 0xFF) * INVDIV; maG = ((matAmbient >> 8) & 0xFF) * INVDIV; maB = (matAmbient & 0xFF) * INVDIV;
			mdR = ((matDiffuse >> 16) & 0xFF) * INVDIV; mdG = ((matDiffuse >> 8) & 0xFF) * INVDIV; mdB = (matDiffuse & 0xFF) * INVDIV;
			msR = ((matSpecular >> 16) & 0xFF) * INVDIV; msG = ((matSpecular >> 8) & 0xFF) * INVDIV; msB = (matSpecular & 0xFF) * INVDIV;
			meR = ((matEmissive >> 16) & 0xFF) * INVDIV; meG = ((matEmissive >> 8) & 0xFF) * INVDIV; meB = (matEmissive & 0xFF) * INVDIV;
			lightAlpha = (matDiffuse >>> 24);
		}

		// Track the vertex indices and calculated colors of the prior non-culled
		// triangle so we can speed up lighting calculations by reusing vertex
		// data the same way a TriangleStripArray reuses them.
		int lastIdx0 = -1, lastIdx1 = -1, lastIdx2 = -1;
		int lastColor0 = 0, lastColor1 = 0, lastColor2 = 0;

		// Track the indices of the previously processed triangle in the strip
		// for Edge AA.
		int prevI0 = -1, prevI1 = -1, prevI2 = -1;
		boolean tEdgeABBoundary = false, tEdgeBCBoundary = false, tEdgeCABoundary = false;

		int triOffset = 0;

		for (int tri_id = 0; tri_id < totalTris; tri_id++, triOffset += 3)
		{
			final int i0 = tris[triOffset];
			final int i1 = tris[triOffset + 1];
			final int i2 = tris[triOffset + 2];

			final int idx0 = i0 << 2;
			final int idx1 = i1 << 2;
			final int idx2 = i2 << 2;

			// Winding is only needed for face culling or two-sided lighting.
			boolean isFrontFace = true;
			if (cullingMode != PolygonMode.CULL_NONE || (hasLighting && twoSide))
			{
				final float ax = vert[idx0], ay = vert[idx0 + 1], aw = vert[idx0 + 3];
				final float bx = vert[idx1], by = vert[idx1 + 1], bw = vert[idx1 + 3];
				final float cx = vert[idx2], cy = vert[idx2 + 1], cw = vert[idx2 + 3];
				final boolean ccw = ((ax * by - ay * bx) * cw +
					(bx * cy - by * cx) * aw + (cx * ay - cy * ax) * bw) > 0.0f;
				isFrontFace = polygonClockwise ^ ccw;
				if ((cullingMode == PolygonMode.CULL_BACK && !isFrontFace) ||
					(cullingMode == PolygonMode.CULL_FRONT && isFrontFace)) { continue; }
			}
			if (outsideFrustum(vert, idx0, idx1, idx2)) { continue; }

			// Do we have vertex colors? If so, prep them here
			if (colorArray != null)
			{
				byte[] components = colorArray.vertArrayByteSize;
				int compCount = colorArray.getComponentCount();
							
				for (int i = 0; i < 3; i++)
				{
					int idx = tris[triOffset + i] * compCount;
							
					inC[i] = (compCount == 3) ?
						(0xFF << 24) | 
						((components[idx + 0] & 0xFF) << 16) |
						((components[idx + 1] & 0xFF) << 8) |
						(components[idx + 2] & 0xFF) :
						((components[idx + 3] & 0xFF) << 24) |
						((components[idx + 0] & 0xFF) << 16) |
						((components[idx + 1] & 0xFF) << 8) |
						(components[idx + 2] & 0xFF);
				}
			}
			else if (hasLighting) { inC[0] = inC[1] = inC[2] = vertices.getDefaultColor(); }

			if (hasLighting)
			{
				calculateLighting(eyePos, vertNorms, material, shadingMode, twoSide && !isFrontFace,
					localCameraLight, lights, lightEyePos, lightEyeDir, curScope, tris, triOffset,
					lastIdx0, lastIdx1, lastIdx2, lastColor0, lastColor1, lastColor2, Triangle.inC);

				// Update light tracker with current triangle's indices and colors
				// as we might very well reuse those for the next one's if this
				// came from a TriangleStripArray (speeding up lighting
				// calculations by a lot).
				lastIdx0 = i0; lastIdx1 = i1; lastIdx2 = i2;
				lastColor0 = Triangle.inC[0];
				lastColor1 = Triangle.inC[1];
				lastColor2 = Triangle.inC[2];
			}

			// Clip against the homogeneous near plane (z >= -w), interpolating
			// positions, texture coordinates and vertex colors before perspective division.
			//
			// First though, check if we even need to clip it at all, and save
			// a method call and a few copy operations if we don't.
			final boolean clipped = vert[idx0 + 2] < -vert[idx0 + 3] ||
				vert[idx1 + 2] < -vert[idx1 + 3] || vert[idx2 + 2] < -vert[idx2 + 3];
			final int outCount = clipped ? clipNearPlane(vert, texc, tris, triOffset, units) : 3;
			if (outCount < 3) { continue; }
			
			final float[] srcV = clipped ? outV : vert;
			final float[][] srcT = clipped ? outT : texc;
			final int[] srcC = clipped ? outC : inC;

			// AA is enabled? Check for shared edge boundaries
			if(hasAA)
			{
				final boolean shared01 = (i0 == prevI0 || i0 == prevI1 || i0 == prevI2) &&
					(i1 == prevI0 || i1 == prevI1 || i1 == prevI2);

				final boolean shared12 = (i1 == prevI0 || i1 == prevI1 || i1 == prevI2) &&
					(i2 == prevI0 || i2 == prevI1 || i2 == prevI2);

				final boolean shared20 = (i2 == prevI0 || i2 == prevI1 || i2 == prevI2) &&
					(i0 == prevI0 || i0 == prevI1 || i0 == prevI2);

				// An edge is a boundary ONLY IF it is NOT shared with the
				// prior triangle.
				tEdgeABBoundary = !shared01;
				tEdgeBCBoundary = !shared12;
				tEdgeCABoundary = !shared20;

				// Update strip history for the next iteration
				prevI0 = i0;
				prevI1 = i1;
				prevI2 = i2;
			}

			/* Triangulate the resulting polygon (3 or 4 vertices) as a fan. */
			for (int fan = 0; fan + 2 < outCount; fan++)
			{
				final int slot = renderableTriangles[0];
				Triangle tri = result[slot];
				if (tri == null) { result[slot] = tri = new Triangle(); }

				if(hasAA)
				{
					if (outCount == 3)
					{
						tri.edgeABBoundary = tEdgeABBoundary;
						tri.edgeBCBoundary = tEdgeBCBoundary;
						tri.edgeCABoundary = tEdgeCABoundary;
					}
					else
					{
						// Near-plane clipped fans should retain the real outer
						// boundaries and completely ignore internal clip split.
						tri.edgeABBoundary = (fan == 0) ? tEdgeABBoundary : false;
						tri.edgeBCBoundary = (fan == 0) ? false : tEdgeBCBoundary;
						tri.edgeCABoundary = (fan == 0) ? false : tEdgeCABoundary;
					}
				}

				final int off0 = clipped ? 0 : idx0;
				final int off1 = clipped ? (fan + 1) << 2 : idx1;
				final int off2 = clipped ? (fan + 2) << 2 : idx2;
				
				// It is faster to calculate the reciprocal of w (1/w) and just
				// multiply vertices and texture coordinates by it, than it is to
				// constantly divide them by W here.
				final float invW0 = 1.0f / srcV[off0 + 3];
				final float invW1 = 1.0f / srcV[off1 + 3];
				final float invW2 = 1.0f / srcV[off2 + 3];
				
				final float za = srcV[off0 + 2] * invW0;
				final float zb = srcV[off1 + 2] * invW1;
				final float zc = srcV[off2 + 2] * invW2;
				
				// Calculate the average Z for front-to-back sorting. Near
				// geometry is placed first, to minimize overdraw.
				tri.sortZ = (za + zb + zc) * -0.3333333334f;

				tri.xA = scaleX * (srcV[off0] * invW0) + addX;
				tri.yA = scaleY * (srcV[off0 + 1] * invW0) + addY;
				tri.zA = scaleZ * za + addZ; tri.iwA  = invW0;
				tri.xB = scaleX * (srcV[off1] * invW1) + addX;
				tri.yB = scaleY * (srcV[off1 + 1] * invW1) + addY;
				tri.zB = scaleZ * zb + addZ; tri.iwB  = invW1;
				tri.xC = scaleX * (srcV[off2] * invW2) + addX;
				tri.yC = scaleY * (srcV[off2 + 1] * invW2) + addY;
				tri.zC = scaleZ * zc + addZ; tri.iwC = invW2;

				if (units != 0)
				{
					if (tri.uv == null || tri.uv.length < units * 6) { tri.uv = new float[units * 6]; }
					final float[] dst = tri.uv;
					final int a = off0 >> 1, b = off1 >> 1, c = off2 >> 1;
					for (int u = 0, j = 0; u < units; u++, j += 6)
					{
						final float[] src = srcT[u];

						// Texture coordinates are stored as s/w and t/w if
						// perspective correction is enabled (undone per-pixel in rasterizer)
						if (perspectiveCorrect)
						{
							dst[j]     = src[a] * invW0; dst[j + 1] = src[a + 1] * invW0;
							dst[j + 2] = src[b] * invW1; dst[j + 3] = src[b + 1] * invW1;
							dst[j + 4] = src[c] * invW2; dst[j + 5] = src[c + 1] * invW2;
						}
						else
						{
							dst[j]     = src[a]; dst[j + 1] = src[a + 1];
							dst[j + 2] = src[b]; dst[j + 3] = src[b + 1];
							dst[j + 4] = src[c]; dst[j + 5] = src[c + 1];
						}
					}
				}

				if (hasColors)
				{
					tri.hasVertexColors = true;
					tri.colorA = srcC[0];
					tri.colorB = srcC[fan + 1];
					tri.colorC = srcC[fan + 2];
				}
				else { tri.hasVertexColors = false; }

				renderableTriangles[0]++;
			}
		}

		return sortFrontToBack(Triangle.result, renderableTriangles[0]);
	}

	private static final void calculateLighting(float[] eyePos, VertexArray vertNorms,
		Material material, int shadingMode, boolean flipNormals,
		boolean localCameraLight, ArrayList<Light> lights, float[] lightEyePos,
		float[] lightEyeDir, int curScope, int[] tris, int triOffset, int prev0,
		int prev1, int prev2, int color0, int color1, int color2, int[] outColors)
	{
		boolean vertColorTrackingEnabled = material.isVertexColorTrackingEnabled();

		// Flat Shading? We calculate only vertex 0 (A) and copy to others
		int firstVertex = (shadingMode == PolygonMode.SHADE_FLAT) ? 2 : 0;
		for (int v = firstVertex; v <= 2; v++)
		{
			final int vertIndex = tris[triOffset + v];

			if(shadingMode != PolygonMode.SHADE_FLAT)
			{
				// Check if this vertex is one of the "reused" ones of a StripArray.
				// If it is, we can just reuse its color from the previous triangle
				// right away, skipping the need to calculate lighting at all.
				// Flat shading doesn't benefit from this (and introduces
				// breakages) since it calculates far less vertices to begin with.
				if (vertIndex == prev0) { outColors[v] = color0; continue; }
				if (vertIndex == prev1) { outColors[v] = color1; continue; }
				if (vertIndex == prev2) { outColors[v] = color2; continue; }
			}
			// Didn't hit any of those above? That means we must calculate the
			// lighting on this vertex.

			// Vertex color tracking is enabled? Then the vertex colors replace
			// the material's diffuse and ambient ones.
			if (vertColorTrackingEnabled)
			{
				int vertColor = outColors[v];
				lightAlpha = (vertColor >>> 24);

				final float vR = ((vertColor >> 16) & 0xFF) * INVDIV;
				final float vG = ((vertColor >> 8)  & 0xFF) * INVDIV;
				final float vB = (vertColor         & 0xFF) * INVDIV;

				mdR = vR; mdG = vG; mdB = vB;
				maR = vR; maG = vG; maB = vB;
			}

			// Normals may be stored as either short or byte
			if (vertNorms.getComponentType() == 1)
			{
				N_EYE[0] = vertNorms.vertArrayByteSize[vertIndex * 3 + 0] * 0.007874016f; // * (1 / 127)
				N_EYE[1] = vertNorms.vertArrayByteSize[vertIndex * 3 + 1] * 0.007874016f;
				N_EYE[2] = vertNorms.vertArrayByteSize[vertIndex * 3 + 2] * 0.007874016f;
			}
			else
			{
				N_EYE[0] = vertNorms.vertArrayShortSize[vertIndex * 3 + 0] * 3.051851E-5f; // * (1 / 32767)
				N_EYE[1] = vertNorms.vertArrayShortSize[vertIndex * 3 + 1] * 3.051851E-5f;
				N_EYE[2] = vertNorms.vertArrayShortSize[vertIndex * 3 + 2] * 3.051851E-5f;
			}

			// Vertex normals must now be multiplied by the normal matrix to
			// reach eye space.
			float nx = N_EYE[0], ny = N_EYE[1], nz = N_EYE[2];
			N_EYE[0] = L_MAT[0] * nx + L_MAT[1] * ny + L_MAT[2] * nz;
			N_EYE[1] = L_MAT[4] * nx + L_MAT[5] * ny + L_MAT[6] * nz;
			N_EYE[2] = L_MAT[8] * nx + L_MAT[9] * ny + L_MAT[10] * nz;

			// Inline M3GMath.normalize() here so we can cut on method call
			// overhead.
			float lenSq = N_EYE[0] * N_EYE[0] + N_EYE[1] * N_EYE[1] + N_EYE[2] * N_EYE[2];
			if (lenSq > 1.0e-30f)
			{
				float invLen = M3GMath.fastInvSqrt(lenSq);
				N_EYE[0] *= invLen;
				N_EYE[1] *= invLen;
				N_EYE[2] *= invLen;
			}
			else { N_EYE[0] = 0.0f; N_EYE[1] = 0.0f; N_EYE[2] = 1.0f; }

			/*
			 * Two-sided lighting, per JSR-184 (PolygonMode): the back face of a
			 * polygon is lit with reversed normals (n' = -n). Front/back is the
			 * same screen-space winding test used for culling, so the caller
			 * passes flipNormals = twoSided && !isFrontFace and the whole
			 * triangle is flipped coherently. The previous per-vertex heuristic
			 * (flip when dot(n, view) < 0) left silhouette vertices unflipped,
			 * shading inward-normal geometry (e.g. tubes) almost black.
			 */
			if (flipNormals)
			{
				N_EYE[0] = -N_EYE[0];
				N_EYE[1] = -N_EYE[1];
				N_EYE[2] = -N_EYE[2];
			}

			V_EYE[0] = eyePos[vertIndex * 4];
			V_EYE[1] = eyePos[vertIndex * 4 + 1];
			V_EYE[2] = eyePos[vertIndex * 4 + 2];

			// Emission color is our base here.
			float r = meR, g = meG, b = meB;

			float viewX, viewY, viewZ;

			if(localCameraLight)
			{
				viewX = -V_EYE[0];
				viewY = -V_EYE[1];
				viewZ = -V_EYE[2];
				float viewLen = M3GMath.fastInvSqrt(viewX * viewX + viewY * viewY + viewZ * viewZ);
				if (viewLen > M3GMath.EPSILON) { viewX *= viewLen; viewY *= viewLen; viewZ *= viewLen; }
			}
			else
			{
				viewX = 0.0f;
				viewY = 0.0f;
				viewZ = 1.0f;
			}

			for (int l = 0; l < lights.size(); l++)
			{
				Light light = lights.get(l);
				final int lightStride = l << 2; // l * 4

				// Skip lights that aren't set to render or are at a different scope.
				if (!light.isRenderingEnabled() || (light.getScope() & curScope) == 0)
				{
					continue;
				}

				int lMode = light.getMode();
				float lIntensity = light.getIntensity();

				int lColor = light.getColor();
				float lR = (((lColor >> 16) & 0xFF) * INVDIV) * lIntensity;
				float lG = (((lColor >> 8) & 0xFF)  * INVDIV) * lIntensity;
				float lB = ((lColor & 0xFF)         * INVDIV) * lIntensity;

				// Ambient Lights only affect the material's ambient according to M3G.
				if (lMode == Light.AMBIENT)
				{
					r += maR * lR; g += maG * lG; b += maB * lB;
					continue; // Skip diffuse and specular entirely on this light.
				}

				// Now for directional, omni or spot lights, we calculate diffuse and specular,
				// so we need their direction and attenuation.
				float lightDirX, lightDirY, lightDirZ;
				float attenuation = 1.0f;

				if (lMode == Light.DIRECTIONAL)
				{
					lightDirX = -lightEyeDir[lightStride];
					lightDirY = -lightEyeDir[lightStride + 1];
					lightDirZ = -lightEyeDir[lightStride + 2];
				}
				else
				{
					// Positional lights use distance attenuation
					float lx = lightEyePos[lightStride] - V_EYE[0];
					float ly = lightEyePos[lightStride + 1] - V_EYE[1];
					float lz = lightEyePos[lightStride + 2] - V_EYE[2];
					float d2 = lx * lx + ly * ly + lz * lz;
					float invDist = M3GMath.fastInvSqrt(d2);

					if (invDist > M3GMath.EPSILON)
					{
						lightDirX = lx * invDist;
						lightDirY = ly * invDist;
						lightDirZ = lz * invDist;

						float dist = d2 * invDist;

						attenuation = M3GMath.fastReciprocal(
							light.getConstantAttenuation() +
							light.getLinearAttenuation() * dist +
							light.getQuadraticAttenuation() * d2
						);
					}
					else
					{
						lightDirX = 0; lightDirY = 0; lightDirZ = 1;
						attenuation = M3GMath.fastReciprocal(light.getConstantAttenuation());
					}

					// Additional directional cone attenuation for SPOT lights
					if (lMode == Light.SPOT)
					{
						float sdX = lightEyeDir[lightStride];
						float sdY = lightEyeDir[lightStride + 1];
						float sdZ = lightEyeDir[lightStride + 2];

						// Negate these light directions, as lightDir points from vertex to
						// light and the spotlights's sd* variables point from
						// light to scene. Evaluating them without any negation resulted
						// in a negative dot product that just got it culled right below.
						float spotDot = (-lightDirX * sdX + -lightDirY * sdY + -lightDirZ * sdZ);

						if (spotDot >= light.cutoffCos)
						{
							attenuation *= (float) Math.pow(spotDot, light.getSpotExponent());
						}
						else { attenuation = 0.0f; }
					}
				}

				if (attenuation <= 0.0f) { continue; }

				nx = N_EYE[0]; ny = N_EYE[1]; nz = N_EYE[2];

				// Calculate Dot Product between the normal and light (N . L)
				float nDotL = nx * lightDirX + ny * lightDirY + nz * lightDirZ;

				if (nDotL > 0.0f)
				{
					// Diffuse lighting
					float diffFactor = nDotL * attenuation;
					r += mdR * lR * diffFactor;
					g += mdG * lG * diffFactor;
					b += mdB * lB * diffFactor;

					// Specular lighting (Gouraud, since we do it per-vertex)
					float hX = lightDirX + viewX, hY = lightDirY + viewY, hZ = lightDirZ + viewZ;
					float hLen = M3GMath.fastInvSqrt(hX * hX + hY * hY + hZ * hZ);

					if (hLen > M3GMath.EPSILON)
					{
						hX *= hLen; hY *= hLen; hZ *= hLen;
						float nDotH = nx * hX + ny * hY + nz * hZ;

						if (nDotH > 0.0f)
						{
							float specFactor = (float) Math.pow(nDotH, shininess) * attenuation;
							r += msR * lR * specFactor;
							g += msG * lG * specFactor;
							b += msB * lB * specFactor;
						}
					}
				}
			}

			// We now have the final color for the vertex
			int ir = (int)(r * 255.0f);
			int ig = (int)(g * 255.0f);
			int ib = (int)(b * 255.0f);

			// Clamp it to the 0-255 range
			ir &= ~(ir >> 31);
			ig &= ~(ig >> 31);
			ib &= ~(ib >> 31);

			ir = (ir | -((255 - ir) >>> 31)) & 0xFF;
			ig = (ig | -((255 - ig) >>> 31)) & 0xFF;
			ib = (ib | -((255 - ib) >>> 31)) & 0xFF;

			outColors[v] = ((lightAlpha & 0xFF) << 24) | (ir << 16) | (ig << 8) | ib;

			// On flat shading we just apply vertex 2's color to the others.
			if (shadingMode == PolygonMode.SHADE_FLAT)
			{
				outColors[0] = outColors[1] = outColors[v];
				break;
			}
		}
	}

	/*
	 * Sutherland-Hodgman clip of one triangle against the homogeneous near plane
	 * z + w >= 0. This is valid for perspective, parallel and generic projection
	 * matrices; camera-space distances are not available for a generic matrix.
	 * Writes the resulting polygon (0, 3 or 4 vertices) into outV/outT and returns
	 * its vertex count. Positions, texture coordinates and vertex colors
	 * interpolate linearly in clip space, which is exact for all.
	 */
	private static int clipNearPlane(float[] inV, float[][] inT, int[] tris, int triOffset, int units)
	{
		int outCount = 0;
		for (int i = 0; i < 3; i++)
		{
			final int j = i == 2 ? 0 : i + 1;
			final int a = tris[triOffset + i] << 2, b = tris[triOffset + j] << 2;
			final float distanceI = inV[a + 2] + inV[a + 3];
			final float distanceJ = inV[b + 2] + inV[b + 3];
			final boolean insideI = distanceI >= 0.0f, insideJ = distanceJ >= 0.0f;

			if (insideI)
			{
				System.arraycopy(inV, a, outV, 4 * outCount, 4);
				for (int u = 0; u < units; u++)
				{
					outT[u][2 * outCount]     = inT[u][a >> 1];
					outT[u][2 * outCount + 1] = inT[u][(a >> 1) + 1];
				}
				outC[outCount++] = inC[i];
			}
			if (insideI != insideJ)
			{
				final float amt = distanceI / (distanceI - distanceJ);
				for (int c = 0; c < 4; c++)
				{
					outV[4 * outCount + c] = inV[a + c] + amt * (inV[b + c] - inV[a + c]);
				}
				for (int u = 0; u < units; u++)
				{
					final float[] src = inT[u];
					final int s = a >> 1, t = b >> 1;
					outT[u][2 * outCount]     = src[s] + amt * (src[t] - src[s]);
					outT[u][2 * outCount + 1] = src[s + 1] + amt * (src[t + 1] - src[s + 1]);
				}

				final int cA = inC[i], cB = inC[j];
				final int alpha = (int) (amt * 256f);

				final int rbA = cA & 0x00FF00FF, rbB = cB & 0x00FF00FF;
				final int agA = (cA >>> 8) & 0x00FF00FF, agB = (cB >>> 8) & 0x00FF00FF;

				final int rb = (rbA + (((rbB - rbA) * alpha) >> 8)) & 0x00FF00FF;
				final int ag = (agA + (((agB - agA) * alpha) >> 8)) & 0x00FF00FF;

				outC[outCount] = rb | (ag << 8);
				outCount++;
			}
		}
		return outCount;
	}

	private static Triangle[] sortFrontToBack(Triangle[] array, int count)
	{
		// No use trying to sort less than 2 triangles
		if (count < 2) { return array; }

		// Insertion sort should be good enough for most M3G apps, as triangle
		// count is often very low.
		for (int i = 1; i < count; i++)
		{
			Triangle tri = array[i];
			int j = i - 1;

			while (j >= 0 && array[j].sortZ < tri.sortZ)
			{
				array[j + 1] = array[j];
				j--;
			}
			array[j + 1] = tri;
		}

		return array;
	}

	private static final boolean outsideFrustum(float[] vert, int idx0, int idx1, int idx2)
	{
		final float w0 = vert[idx0 + 3], w1 = vert[idx1 + 3], w2 = vert[idx2 + 3];

		if (vert[idx0]     < -w0 && vert[idx1]     < -w1 && vert[idx2]     < -w2) { return true; }
		if (vert[idx0]     >  w0 && vert[idx1]     >  w1 && vert[idx2]     >  w2) { return true; }

		if (vert[idx0 + 1] < -w0 && vert[idx1 + 1] < -w1 && vert[idx2 + 1] < -w2) { return true; }
		if (vert[idx0 + 1] >  w0 && vert[idx1 + 1] >  w1 && vert[idx2 + 1] >  w2) { return true; }

		if (vert[idx0 + 2] < -w0 && vert[idx1 + 2] < -w1 && vert[idx2 + 2] < -w2) { return true; }
		if (vert[idx0 + 2] >  w0 && vert[idx1 + 2] >  w1 && vert[idx2 + 2] >  w2) { return true; }

		return false;
	}
}
