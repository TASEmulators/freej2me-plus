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

// Precalculated general decoder tables, extracted from opencore-amr.
final class AMRNBPrecalcTables
{
	static final byte[] frameParamNum = {17, 19, 19, 19, 19, 23, 39, 57, 5};

	static final byte[] startPos2p9b = {0, 2, 0, 3, 0, 2, 0, 3, 1, 3, 2, 4, 1,
		4, 1, 4};

	static final byte[] wmfFrameBytesByMode = {12, 13, 15, 17, 19, 20, 26, 31,
		5, 6, 5, 5, 0, 0, 0, 0};
	
	static final byte[] grayToBinary = {0, 1, 3, 2, 5, 6, 4, 7};
	
	static final short[] ltpInterpCoeffs6 = {29443, 28346, 25207, 20449, 14701,
		8693, 3143, -1352, -4402, -5865, -5850, -4673, -2783,
		-672, 1211, 2536, 3130, 2991, 2259,
		1170, 0, -1001, -1652, -1868, -1666,
		-1147, -464, 218, 756, 1060, 1099,
		904, 550, 135, -245, -514, -634,
		-602, -451, -231, 0, 191, 308,
		340, 296, 198, 78, -36, -120,
		-163, -165, -132, -79, -19, 34,
		73, 91, 89, 70, 38, 0};
	
	static final short[] cosLspTable = {32767, 32729, 32610, 32413, 32138,
		31786, 31357, 30853, 30274, 29622, 28899, 28106, 27246, 26320, 25330,
		24279, 23170, 22006, 20788, 19520, 18205, 16846, 15447, 14010, 12540,
		11039, 9512, 7962, 6393, 4808, 3212, 1608, 0, -1608, -3212, -4808,
		-6393, -7962, -9512, -11039, -12540, -14010, -15447, -16846, -18205,
		-19520, -20788, -22006, -23170, -24279, -25330, -26320, -27246, -28106,
		-28899, -29622, -30274, -30853, -31357, -31786, -32138, -32413, -32610,
		-32729, -32768};

	static final short[] lsfPredFactors3 = {9556, 10769, 12571, 13292, 14381,
		11651, 10588, 9767, 8593, 6484};
	
	static final short[] phaseDispLowFilterAMR795 = {26777, 801, 2505, -683,
		-1382, 582, 604, -1274, 3511, -5894, 4534, -499, -1940, 3011, -5058,
		5614, -1990, -1061, -1459, 4442, -700, -5335, 4609, 452, -589, -3352,
		2953, 1267, -1212, -2590, 1731, 3670, -4475, -975, 4391, -2537, 949,
		-1363, -979, 5734};
	
	static final short[] phaseDispMidFilterAMR795 = {30274, 3831, -4036, 2972,
		-1048, -1002, 2477, -3043, 2815, -2231, 1753, -1611, 1714, -1775, 1543,
		-1008, 429, -169, 472, -1264, 2176, -2706, 2523, -1621, 344, 826,
		-1529, 1724, -1657, 1701, -2063, 2644, -3060, 2897, -1978, 557, 780,
		-1369, 842, 655};
	
	static final short[] phaseDispLowFilter = {14690, 11518, 1268, -2761, -5671,
		7514, -35, -2807, -3040, 4823, 2952, -8424, 3785, 1455, 2179, -8637,
		8051, -2103, -1454, 777, 1108, -2385, 2254, -363, -674, -2103, 6046,
		-5681, 1072, 3123, -5058, 5312, -2329, -3728, 6924, -3889, 675, -1775,
		29, 10145};
	
	static final short[] phaseDispMidFilter = {30274, 3831, -4036, 2972, -1048,
		-1002, 2477, -3043, 2815, -2231, 1753, -1611, 1714, -1775, 1543, -1008,
		429, -169, 472, -1264, 2176, -2706, 2523, -1621, 344, 826, -1529, 1724,
		-1657, 1701, -2063, 2644, -3060, 2897, -1978, 557, 780, -1369, 842,
		655};
}
