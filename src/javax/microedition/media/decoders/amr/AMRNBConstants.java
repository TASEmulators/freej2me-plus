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

final class AMRNBConstants
{
    public static final short FRAME_SIZE = 160;
    public static final byte SUBF_SIZE = 40;
    public static final byte CODE_SIZE = 40;
    public static final byte TRACKNUM = 5;

    // Number of tracks for the 10.2Kbps mode
    public static final byte TRACKNUM_AMR102 = 4;

    // LP filter orders
    public static final byte LP_ORDER = 10;
    public static final byte LP_ORDER1 = LP_ORDER + 1;

    // Minimum gap between LSFs after quantization.
    public static final short LSF_SPACE = 205;

    // Q15 LSP prediction factor for 12.2Kbps mode.
    public static final short LSP_PRED_FAC_AMR122 = 21299;

    // Minimum pitch lag on the 12.2Kbps mode.
    public static final byte PITCH_LAG_MIN_AMR122 = 18;

    // Minimum pitch lag for all other AMR modes.
    public static final byte PITCH_LAG_MIN = 20;

    // Maximum pitch lag for all AMR modes.
    public static final short PITCH_LAG_MAX = 143;

    // Size of the interpolation filter
    public static final byte INTERP_FILTER_SIZE = 11;

    // Maximum value for pitch sharpening when decoding gains.
    public static final short PITCH_SHARP_MAX = 13017;

    // Minimum value for pitch sharpening when decoding gains.
    public static final byte PITCH_SHARP_MIN = 0;

    // Maximum amount of parameters allowed in a quantized param vector.
    public static final byte MAX_PARAMS = 58;

    // Maximum amount of serial bits allowed in the ETS-decoded buffer.
    public static final short MAX_SERIAL_BITS = 244;

    // AMR mode constants.
    public static final byte AMR475 = 0;
    public static final byte AMR515 = 1;
    public static final byte AMR59 = 2;
    public static final byte AMR67 = 3;
    public static final byte AMR74 = 4;
    public static final byte AMR795 = 5;
    public static final byte AMR102 = 6;
    public static final byte AMR122 = 7;
    public static final byte AMRDTX = 8; // Not supported, left for later
    public static final byte N_MODES = 9;
}
