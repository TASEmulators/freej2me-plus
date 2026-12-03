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
package javax.microedition.media.decoders.amr;

// Fixed-Point math operations taken from opencore-amr. Makes more sense than
// reimplementing absolutely everything from scratch for no reason.
// 
// All i did was clean it up a bit (many shifts in the original code served no
// real purpose here due to the immediate casts to short for example), and use
// some Java facilities when possible, like Integer.numberOfLeadingZeros().
final class AMRNBOperations
{
	public static final int MAX_32 = 0x7fffffff;
	public static final int MIN_32 = -0x80000000;
	public static final int MAX_16 = 0x7fff;
	public static final int MIN_16 = -0x8000;

	static final short[] invSqrtTable = {
		32767, 31790, 30894, 30070, 29309, 28602, 27945, 27330,
		26755, 26214, 25705, 25225, 24770, 24339, 23930, 23541,
		23170, 22817, 22479, 22155, 21845, 21548, 21263, 20988,
		20724, 20470, 20225, 19988, 19760, 19539, 19326, 19119,
		18919, 18725, 18536, 18354, 18176, 18004, 17837, 17674,
		17515, 17361, 17211, 17064, 16921, 16782, 16646, 16514, 16384
	};

	static final short[] log2Table = {
		0, 1455, 2866, 4236, 5568, 6863, 8124, 9352,
		10549, 11716, 12855, 13967, 15054, 16117, 17156, 18172,
		19167, 20142, 21097, 22033, 22951, 23852, 24735, 25603,
		26455, 27291, 28113, 28922, 29716, 30497, 31266, 32023, 32767
	};

	static final short[] pow2Table = {
		16384, 16743, 17109, 17484, 17867, 18258, 18658, 19066,
		19484, 19911, 20347, 20792, 21247, 21713, 22188, 22674,
		23170, 23678, 24196, 24726, 25268, 25821, 26386, 26964,
		27554, 28158, 28774, 29405, 30048, 30706, 31379, 32066, 32767
	};

	/** basic_op_c_equivalent.h L_add */
	public static int add32(int L_var1, int L_var2)
	{
		final int L_sum = L_var1 + L_var2;
		if (((L_var1 ^ L_sum) & (L_var2 ^ L_sum)) < 0)
		{
			return L_var1 < 0 ? MIN_32 : MAX_32;
		}
		return L_sum;
	}

	/** basic_op_c_equivalent.h L_sub */
	public static int sub32(int L_var1, int L_var2)
	{
		final int L_diff = L_var1 - L_var2;
		if (((L_var1 ^ L_var2) & (L_var1 ^ L_diff)) < 0)
		{
			return L_var1 < 0 ? MIN_32 : MAX_32;
		}
		return L_diff;
	}

	public static int mulAcc32(int L_var3, int var1, int var2)
	{
		final int result = var1 * var2;
		if (result == 0x40000000) { return MAX_32; }
		
		return add32(L_var3, result << 1);
	}

	public static int mult32(int var1, int var2)
	{
		final int L_product = var1 * var2;
		return (L_product == 0x40000000) ? MAX_32 : (L_product << 1);
	}

	public static int mulSub32(int L_var3, int var1, int var2)
	{
		return sub32(L_var3, mult32(var1, var2));
	}

	public static int mult16(int var1, int var2)
	{
		final int product = (var1 * var2) >> 15;
		return (product > MAX_16) ? MAX_16 : product;
	}

	public static int negate16(int var1)
	{
		return (var1 == MIN_16) ? MAX_16 : -var1;
	}

	public static int shiftLeft16(int var1, int var2)
	{
		if (var2 < 0)
		{
			var2 = -var2;
			return (var2 < 15) ? (var1 >> var2) : 0;
		}
		
		final int var_out = (short) (var1 << var2);
		if ((var_out >> var2) != var1) { return (var1 >> 15) ^ MAX_16; }
		
		return var_out;
	}

	public static int shiftLeft32(int L_var1, int var2)
	{
		if (var2 > 0)
		{
			final int L_var_out = L_var1 << var2;
			if ((L_var_out >> var2) != L_var1) { return (L_var1 >> 31) ^ MAX_32; }
			
			return L_var_out;
		}
		var2 = -var2;
		
		return (var2 < 31) ? (L_var1 >> var2) : 0;
	}

	public static int shiftRight32(int L_var1, int var2)
	{
		if (var2 > 0) { return (var2 < 31) ? (L_var1 >> var2) : 0; }
		var2 = -var2;
		
		final int L_var_out = L_var1 << var2;
		if ((L_var_out >> var2) != L_var1) { return (L_var1 >> 31) ^ MAX_32; }
		
		return L_var_out;
	}

	public static int add16(int var1, int var2)
	{
		final int sum = var1 + var2;
		if (sum > MAX_16) { return MAX_16; }
		if (sum < MIN_16) { return MIN_16; }
		
		return sum;
	}

	public static int sub16(int var1, int var2) {
		final int diff = var1 - var2;
		if (diff > MAX_16) { return MAX_16; }
		if (diff < MIN_16) { return MIN_16; }
		
		return diff;
	}

	public static int shiftRight16(int var1, int var2) {
		if (var2 == 0) { return var1; }
		if (var2 > 0) { return var1 >> Math.min(var2, 15); }
		
		var2 = Math.min(-var2, 15);
		int result = (short) (var1 << var2);
		if ((result >> var2) != var1) { return var1 > 0 ? MAX_16 : MIN_16; }
		return result;
	}

	/** round.cpp pv_round */
	public static int round16(int L_var1)
	{
		return add32(L_var1, 0x00008000) >> 16;
	}

	public static int shiftRightRound16(int var1, int var2)
	{
		if (var2 > 15) { return 0; }
		
		int var_out = shiftRight16(var1, var2);
		if (var2 > 0 && (var1 & (1 << (var2 - 1))) != 0) { var_out++; }
		return var_out;
	}

	public static int div16(int var1, int var2)
	{
		if (var1 > var2 || var1 < 0 || var1 == 0) { return 0; }
		if (var1 == var2) { return MAX_16; }
		
		int var_out = 0;
		int L_num = var1;
		final int L_denom = var2;
		final int L_denom_by_2 = L_denom << 1;
		final int L_denom_by_4 = L_denom << 2;
		for (int iteration = 5; iteration > 0; iteration--)
		{
			var_out <<= 3;
			L_num <<= 3;
			if (L_num >= L_denom_by_4)
			{
				L_num -= L_denom_by_4;
				var_out |= 4;
			}
			if (L_num >= L_denom_by_2)
			{
				L_num -= L_denom_by_2;
				var_out |= 2;
			}
			if (L_num >= L_denom)
			{
				L_num -= L_denom;
				var_out |= 1;
			}
		}
		
		return var_out;
	}

	public static int shiftRightRound32(int L_var1, int var2)
	{
		if (var2 > 31) { return 0; }
		
		int result = shiftRight32(L_var1, var2);
		if (var2 > 0 && (L_var1 & (1 << (var2 - 1))) != 0) { result++; }
		
		return result;
	}

	public static int norm32(int L_var1)
	{
		if (L_var1 == 0) { return 0; }
		
		final int y = L_var1 - (L_var1 < 0 ? 1 : 0);
		return Integer.numberOfLeadingZeros(y ^ (y >> 31)) - 1;
	}

	public static int norm16(int var1)
	{
		if (var1 == 0) { return 0; }

		final short y = (short) (var1 - (var1 < 0 ? 1 : 0));
		return Integer.numberOfLeadingZeros((y ^ (y >> 15)) & 0xffff) - 17;
	}

	public static int invSqrt(int L_x)
	{
		if (L_x <= 0) { return 0x3fffffff; }
		
		int exp = norm32(L_x);
		L_x <<= exp;
		exp = 30 - exp;
		if ((exp & 1) == 0) { L_x >>= 1; }
		
		exp = (exp >> 1) + 1;
		L_x >>= 9;

		final int i = (L_x >> 16) - 16;
		final int a = (L_x >> 1) & 0x7fff;
		int L_y = invSqrtTable[i] << 16;
		final int tmp = invSqrtTable[i] - invSqrtTable[i + 1];
		L_y -= (tmp * a) << 1;
		return L_y >> exp;
	}

	public static void log2Norm(int L_x, int exp, short[] exponent, short[] fraction)
	{
		if (L_x <= 0)
		{
			exponent[0] = 0;
			fraction[0] = 0;
			return;
		}
		
		exponent[0] = (short) (30 - exp);
		L_x >>= 10;
		final int i = (L_x >> 15) - 32;
		final int a = L_x & 0x7fff;
		int L_y = log2Table[i] << 16;
		L_y -= ((log2Table[i] - log2Table[i + 1]) * a) << 1;
		fraction[0] = (short) (L_y >> 16);
	}

	public static void log2(int L_x, short[] pExponent, short[] pFraction)
	{
		final int exp = norm32(L_x);
		log2Norm(L_x << exp, exp, pExponent, pFraction);
	}

	public static int pow2(int exponent, int fraction) 
	{
		int L_x = mult32(fraction, 32);
		final int i = (L_x >> 16) & 31;
		final int a = (L_x >> 1) & 0x7fff;
		L_x = pow2Table[i] << 16;
		L_x = mulSub32(L_x, pow2Table[i] - pow2Table[i + 1], a);
		return shiftRightRound32(L_x, 30 - exponent);
	}

	public static short read16LE(byte[] b, int off)
	{
		return (short) ((b[off] & 0xff) | (b[off + 1] << 8));
	}

	public static void write16LE(byte[] b, int off, int v)
	{
		b[off] = (byte) v;
		b[off + 1] = (byte) (v >> 8);
	}
}
