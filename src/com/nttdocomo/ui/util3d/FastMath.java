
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

// TODO: This is supposed to be "fast", but i don't think we really need to make low-level optimizations since modern devices are MUCH faster
public class FastMath 
{
	static final float ONE = 4096.0f;

	static void checkFinite(float v) 
	{
		if (Float.isNaN(v) || Float.isInfinite(v)) 
		{
			throw new IllegalArgumentException("Value must be finite.");
		}
	}

	public static int floatToInnerInt(float v) 
	{
		checkFinite(v);
		return (int) (v * ONE);
	}

	public static float innerIntToFloat(int v) 
	{
		return v / ONE;
	}

	public static float abs(float a) 
	{
		checkFinite(a);
		return a <= 0.0f ? 0.0f - a : a;
	}

	public static float add(float x, float y) 
	{
		checkFinite(x);
		checkFinite(y);
		return x + y;
	}

	public static float sub(float x, float y) 
	{
		checkFinite(x);
		checkFinite(y);
		return x - y;
	}

	public static float mul(float x, float y) 
	{
		checkFinite(x);
		checkFinite(y);
		return x * y;
	}

	public static float div(float x, float y) 
	{
		checkFinite(x);
		checkFinite(y);
		if (y == 0.0f || floatToInnerInt(y) == 0) 
		{
			throw new ArithmeticException("Division by zero.");
		}
		return x / y;
	}

	public static float sqrt(float x) 
	{
		checkFinite(x);
		if (x < 0.0f || floatToInnerInt(x) < 0) 
		{
			throw new ArithmeticException("Value must be non-negative.");
		}
		return (float) Math.sqrt(x);
	}

	public static float sin(float a) 
	{
		checkFinite(a);
		return (float) Math.sin(Math.toRadians(a));
	}

	public static float cos(float a) 
	{
		checkFinite(a);
		return (float) Math.cos(Math.toRadians(a));
	}

	public static float tan(float a) 
	{
		checkFinite(a);
		float rem = a % 180.0f;
		if (rem == 90.0f || rem == -90.0f) 
		{
			return Math.sin(Math.toRadians(a)) >= 0.0 ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
		}
		return (float) Math.tan(Math.toRadians(a));
	}

	public static float asin(float a) 
	{
		checkFinite(a);
		if (a < -1.0f || a > 1.0f) 
		{
			throw new ArithmeticException("Value must be in the range [-1, 1].");
		}
		return (float) Math.toDegrees(Math.asin(a));
	}

	public static float acos(float a) 
	{
		checkFinite(a);
		if (a < -1.0f || a > 1.0f) 
		{
			throw new ArithmeticException("Value must be in the range [-1, 1].");
		}
		return (float) Math.toDegrees(Math.acos(a));
	}

	public static float atan(float a) 
	{
		checkFinite(a);
		return (float) Math.toDegrees(Math.atan(a));
	}

	public static float atan2(float a, float b) 
	{
		checkFinite(a);
		checkFinite(b);
		if (a == 0.0f && b == 0.0f) { return Float.NaN; }
		if (a == 0.0f) { return 90.0f; }
		if (b == 0.0f) { return 0.0f; }

		float angle = (float) Math.toDegrees(Math.atan((double) b / (double) a));
		if (angle < 0.0f) { angle += 180.0f; }
		return angle >= 180.0f ? 0.0f : angle;
	}
}
