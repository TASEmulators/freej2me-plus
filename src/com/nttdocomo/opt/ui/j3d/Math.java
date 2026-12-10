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
package com.nttdocomo.opt.ui.j3d;

import com.mascotcapsule.micro3d.v3.Util3D;

public class Math 
{
	public static int sqrt(int x) { return Util3D.sqrt(x); }
	
	public static int sin(int a) { return Util3D.sin(a); }
	
	public static int cos(int a) { return Util3D.cos(a); }
	
	public static int atan2(int a, int b)
	{
		double angle = java.lang.Math.atan2((double) a, (double) b);
		if (angle < 0) { angle += 2.0 * java.lang.Math.PI; }
		
		int result = (int) java.lang.Math.round(angle * (4096.0 / (2.0 * java.lang.Math.PI)));
		if (result >= 4096) { result &= 0xFFF; }
		
		return result;
	}
}
