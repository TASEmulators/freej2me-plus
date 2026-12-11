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
package com.nttdocomo.ui.util3d;

public class Transform 
{
	private float[] matrix;

	public Transform() 
	{
		matrix = new float[16];
		setIdentity();
	}

	public Transform(Transform transform) 
	{
		if (transform == null) { throw new NullPointerException("Null transform received"); }

		matrix = new float[16];
		System.arraycopy(transform.matrix, 0, this.matrix, 0, 16);
	}

	public void set(Transform transform) 
	{
		if (transform == null) { throw new NullPointerException("Null transform received"); }
		System.arraycopy(transform.matrix, 0, this.matrix, 0, 16);
	}

	public void set(float[] matrix) 
	{
		if (matrix == null) { throw new NullPointerException("Null matrix received"); }
		if (matrix.length < 16) { throw new IllegalArgumentException("Matrix must have at least 16 elements."); }

		for (int i = 0; i < 16; i++) { FastMath.checkFinite(matrix[i]); }
		
		System.arraycopy(matrix, 0, this.matrix, 0, 16);
	}

	public void get(float[] matrix) 
	{
		if (matrix == null) { throw new NullPointerException("Null matrix received"); }
		if (matrix.length < 16) { throw new IllegalArgumentException("Matrix must have at least 16 elements."); }

		System.arraycopy(this.matrix, 0, matrix, 0, 16);
	}

	public float get(int index) 
	{
		if (index < 0 || index >= 16) { throw new IllegalArgumentException("Index out of bounds."); }
		return matrix[index];
	}

	public void set(int index, float value) 
	{
		if (index < 0 || index >= 16) { throw new IllegalArgumentException("Index out of bounds."); }
		FastMath.checkFinite(value);

		matrix[index] = value;
	}

	public void setIdentity() 
	{
		matrix[0] = 1;  matrix[1] = 0;  matrix[2] = 0;  matrix[3] = 0;
		matrix[4] = 0;  matrix[5] = 1;  matrix[6] = 0;  matrix[7] = 0;
		matrix[8] = 0;  matrix[9] = 0;  matrix[10] = 1; matrix[11] = 0;
		matrix[12] = 0; matrix[13] = 0; matrix[14] = 0; matrix[15] = 1;
	}

	public void invert()
	{
		float s0 = this.matrix[0] * this.matrix[5] - this.matrix[4] * this.matrix[1];
		float s1 = this.matrix[0] * this.matrix[6] - this.matrix[4] * this.matrix[2];
		float s2 = this.matrix[0] * this.matrix[7] - this.matrix[4] * this.matrix[3];
		float s3 = this.matrix[1] * this.matrix[6] - this.matrix[5] * this.matrix[2];
		float s4 = this.matrix[1] * this.matrix[7] - this.matrix[5] * this.matrix[3];
		float s5 = this.matrix[2] * this.matrix[7] - this.matrix[6] * this.matrix[3];

		float c0 = this.matrix[8]  * this.matrix[13] - this.matrix[12] * this.matrix[9];
		float c1 = this.matrix[8]  * this.matrix[14] - this.matrix[12] * this.matrix[10];
		float c2 = this.matrix[8]  * this.matrix[15] - this.matrix[12] * this.matrix[11];
		float c3 = this.matrix[9]  * this.matrix[14] - this.matrix[13] * this.matrix[10];
		float c4 = this.matrix[9]  * this.matrix[15] - this.matrix[13] * this.matrix[11];
		float c5 = this.matrix[10] * this.matrix[15] - this.matrix[14] * this.matrix[11];

		float det = s0 * c5 - s1 * c4 + s2 * c3 + s3 * c2 - s4 * c1 + s5 * c0;
		if (det == 0.0f || Float.isNaN(det) || Float.isInfinite(det)) 
		{
			throw new ArithmeticException("This transform matrix cannot be inverted.");
		}

		float invDet = 1.0f / det;
		float[] m = this.matrix;

		this.matrix = new float[]
		{
			( m[5] * c5 - m[6] * c4 + m[7] * c3) * invDet,
			(-m[1] * c5 + m[2] * c4 - m[3] * c3) * invDet,
			( m[13] * s5 - m[14] * s4 + m[15] * s3) * invDet,
			(-m[9] * s5 + m[10] * s4 - m[11] * s3) * invDet,

			(-m[4] * c5 + m[6] * c2 - m[7] * c1) * invDet,
			( m[0] * c5 - m[2] * c2 + m[3] * c1) * invDet,
			(-m[12] * s5 + m[14] * s2 - m[15] * s1) * invDet,
			( m[8] * s5 - m[10] * s2 + m[11] * s1) * invDet,

			( m[4] * c4 - m[5] * c2 + m[7] * c0) * invDet,
			(-m[0] * c4 + m[1] * c2 - m[3] * c0) * invDet,
			( m[12] * s4 - m[13] * s2 + m[15] * s0) * invDet,
			(-m[8] * s4 + m[9] * s2 - m[11] * s0) * invDet,

			(-m[4] * c3 + m[5] * c1 - m[6] * c0) * invDet,
			( m[0] * c3 - m[1] * c1 + m[2] * c0) * invDet,
			(-m[12] * s3 + m[13] * s1 - m[14] * s0) * invDet,
			( m[8] * s3 - m[9] * s1 + m[10] * s0) * invDet
		};
	}

	public void transpose() 
	{
		float[] m = matrix;
		float tmp;
		tmp = m[1];  m[1]  = m[4];  m[4]  = tmp;
		tmp = m[2];  m[2]  = m[8];  m[8]  = tmp;
		tmp = m[3];  m[3]  = m[12]; m[12] = tmp;
		tmp = m[6];  m[6]  = m[9];  m[9]  = tmp;
		tmp = m[7];  m[7]  = m[13]; m[13] = tmp;
		tmp = m[11]; m[11] = m[14]; m[14] = tmp;
	}

	public void multiply(Transform transform) 
	{
		if (transform == null) { throw new NullPointerException("Transform cannot be null"); }
		multiplyArray(transform.matrix);
	}

	private void multiplyArray(float[] m2) 
	{
		float[] m1 = this.matrix;
		float[] result = new float[16];

		for (int i = 0; i < 4; i++) 
		{
			int row = i * 4;
			for (int j = 0; j < 4; j++) 
			{
				result[row + j] = m1[row + 0] * m2[0 + j] +
								  m1[row + 1] * m2[4 + j] +
								  m1[row + 2] * m2[8 + j] +
								  m1[row + 3] * m2[12 + j];
			}
		}
		System.arraycopy(result, 0, this.matrix, 0, 16);
	}

	public void scale(float x, float y, float z) 
	{
		FastMath.checkFinite(x);
		FastMath.checkFinite(y);
		FastMath.checkFinite(z);

		multiplyArray(new float[] {
			x, 0, 0, 0,
			0, y, 0, 0,
			0, 0, z, 0,
			0, 0, 0, 1
		});
	}

	public void scale(Vector3D v) 
	{
		if (v == null) { throw new NullPointerException("Vector3D cannot be null"); }
		scale(v.getX(), v.getY(), v.getZ());
	}

	public void rotate(float x, float y, float z, float angle) 
	{
		FastMath.checkFinite(x);
		FastMath.checkFinite(y);
		FastMath.checkFinite(z);
		FastMath.checkFinite(angle);

		if (angle == 0.0f) { return; }

		if (FastMath.floatToInnerInt(x) == 0 &&
			FastMath.floatToInnerInt(y) == 0 &&
			FastMath.floatToInnerInt(z) == 0) 
		{
			throw new IllegalArgumentException("Rotation axis cannot be zero.");
		}

		double len = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
		if (len == 0.0) { throw new IllegalArgumentException("Rotation axis cannot be zero."); }

		float nx = (float) (x / len);
		float ny = (float) (y / len);
		float nz = (float) (z / len);

		double rad = Math.toRadians(angle);
		float c = (float) Math.cos(rad);
		float s = (float) Math.sin(rad);
		float omc = 1.0f - c;

		multiplyArray(new float[] {
			nx * nx * omc + c,      nx * ny * omc - nz * s, nx * nz * omc + ny * s, 0,
			ny * nx * omc + nz * s, ny * ny * omc + c,      ny * nz * omc - nx * s, 0,
			nx * nz * omc - ny * s, ny * nz * omc + nx * s, nz * nz * omc + c,      0,
			0,                      0,                      0,                      1
		});
	}

	public void rotate(Vector3D v, float angle) 
	{
		if (v == null) { throw new NullPointerException("Vector3D cannot be null"); }
		rotate(v.getX(), v.getY(), v.getZ(), angle);
	}

	public void rotateQuat(float x, float y, float z, float w) 
	{
		FastMath.checkFinite(x);
		FastMath.checkFinite(y);
		FastMath.checkFinite(z);
		FastMath.checkFinite(w);

		if (FastMath.floatToInnerInt(x) == 0 &&
			FastMath.floatToInnerInt(y) == 0 &&
			FastMath.floatToInnerInt(z) == 0 &&
			FastMath.floatToInnerInt(w) == 0) 
		{
			throw new IllegalArgumentException("Quaternion cannot be zero.");
		}

		double len = Math.sqrt((double) x * x + (double) y * y + (double) z * z + (double) w * w);
		if (len == 0.0) { throw new IllegalArgumentException("Quaternion cannot be zero."); }

		float qx = (float) (x / len);
		float qy = (float) (y / len);
		float qz = (float) (z / len);
		float qw = (float) (w / len);

		float xx2 = 2.0f * qx * qx;
		float yy2 = 2.0f * qy * qy;
		float zz2 = 2.0f * qz * qz;
		float xy2 = 2.0f * qx * qy;
		float xz2 = 2.0f * qx * qz;
		float yz2 = 2.0f * qy * qz;
		float xw2 = 2.0f * qx * qw;
		float yw2 = 2.0f * qy * qw;
		float zw2 = 2.0f * qz * qw;

		multiplyArray(new float[] {
			1.0f - (yy2 + zz2), xy2 - zw2,          xz2 + yw2,          0,
			xy2 + zw2,          1.0f - (xx2 + zz2), yz2 - xw2,          0,
			xz2 - yw2,          yz2 + xw2,          1.0f - (xx2 + yy2), 0,
			0,                  0,                  0,                  1
		});
	}

	public void rotateQuat(Vector3D v, float w) 
	{
		if (v == null) { throw new NullPointerException("Vector3D cannot be null"); }
		rotateQuat(v.getX(), v.getY(), v.getZ(), w);
	}

	public void translate(float x, float y, float z) 
	{
		FastMath.checkFinite(x);
		FastMath.checkFinite(y);
		FastMath.checkFinite(z);

		multiplyArray(new float[] {
			1, 0, 0, x,
			0, 1, 0, y,
			0, 0, 1, z,
			0, 0, 0, 1
		});
	}

	public void translate(Vector3D v) 
	{
		if (v == null) { throw new NullPointerException("Vector3D cannot be null"); }
		translate(v.getX(), v.getY(), v.getZ());
	}

	public void lookAt(Vector3D position, Vector3D look, Vector3D up) 
	{
		if (position == null || look == null || up == null) 
		{
			throw new NullPointerException("Received a null argument");
		}

		int px = FastMath.floatToInnerInt(position.getX());
		int py = FastMath.floatToInnerInt(position.getY());
		int pz = FastMath.floatToInnerInt(position.getZ());
		int lx = FastMath.floatToInnerInt(look.getX());
		int ly = FastMath.floatToInnerInt(look.getY());
		int lz = FastMath.floatToInnerInt(look.getZ());
		int ux = FastMath.floatToInnerInt(up.getX());
		int uy = FastMath.floatToInnerInt(up.getY());
		int uz = FastMath.floatToInnerInt(up.getZ());

		if (ux == 0 && uy == 0 && uz == 0) 
		{
			throw new IllegalArgumentException("Up vector cannot be zero.");
		}

		int dfx = lx - px;
		int dfy = ly - py;
		int dfz = lz - pz;
		if (dfx == 0 && dfy == 0 && dfz == 0) 
		{
			throw new IllegalArgumentException("Position and look points cannot be equal.");
		}

		long cx = (long) dfy * uz - (long) dfz * uy;
		long cy = (long) dfz * ux - (long) dfx * uz;
		long cz = (long) dfx * uy - (long) dfy * ux;
		if (cx == 0L && cy == 0L && cz == 0L) 
		{
			throw new IllegalArgumentException("Look direction and up vector cannot be parallel.");
		}

		// This follows opt.ui.j3d, as this package is mostly a float version of it.

		// Forward = normalize(look - position)
		double fx = (double) look.getX() - position.getX();
		double fy = (double) look.getY() - position.getY();
		double fz = (double) look.getZ() - position.getZ();
		double flen = Math.sqrt(fx * fx + fy * fy + fz * fz);
		if (flen == 0.0) { throw new IllegalArgumentException("Position and look points cannot be equal."); }
		fx /= flen; fy /= flen; fz /= flen;

		// side = normalize(forward x up)
		double sx = fy * up.getZ() - fz * up.getY();
		double sy = fz * up.getX() - fx * up.getZ();
		double sz = fx * up.getY() - fy * up.getX();
		double slen = Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (slen == 0.0) { throw new IllegalArgumentException("Look direction and up vector cannot be parallel."); }
		sx /= slen; sy /= slen; sz /= slen;

		// up = forward x side
		double vx = fy * sz - fz * sy;
		double vy = fz * sx - fx * sz;
		double vz = fx * sy - fy * sx;

		double posX = position.getX();
		double posY = position.getY();
		double posZ = position.getZ();

		// Row 4 is intentionally preserved according to DoJa
		matrix[0] = (float) sx; matrix[1] = (float) sy; matrix[2]  = (float) sz; matrix[3]  = (float) -(sx * posX + sy * posY + sz * posZ);
		matrix[4] = (float) vx; matrix[5] = (float) vy; matrix[6]  = (float) vz; matrix[7]  = (float) -(vx * posX + vy * posY + vz * posZ);
		matrix[8] = (float) fx; matrix[9] = (float) fy; matrix[10] = (float) fz; matrix[11] = (float) -(fx * posX + fy * posY + fz * posZ);
	}

	public void transVector(Vector3D v, Vector3D result) 
	{
		if (v == null || result == null) { throw new NullPointerException("Null Vector3D Received"); }

		float vx = v.getX();
		float vy = v.getY();
		float vz = v.getZ();

		// Row 4 is ignored according to DoJa (this is treated as a 4x3 affine transform)
		float rx = matrix[0] * vx + matrix[1] * vy + matrix[2]  * vz + matrix[3];
		float ry = matrix[4] * vx + matrix[5] * vy + matrix[6]  * vz + matrix[7];
		float rz = matrix[8] * vx + matrix[9] * vy + matrix[10] * vz + matrix[11];

		result.set(rx, ry, rz);
	}
}
