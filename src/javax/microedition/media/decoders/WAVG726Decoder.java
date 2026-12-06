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
package javax.microedition.media.decoders;

// ITU-T G.726 decoder. Used mostly for ADPCM in DoJa iMelody files. By
// definition, this covers G.721 and G.723. Note that G.723.1 is its own
// separate thing and not part of G.726, despite the name indicating otherwise.
// 
// Reference: https://www.itu.int/rec/T-REC-G.726-199012-I/en
public final class WAVG726Decoder
{
	public static final int RATE_16KBPS = 2; // G.726's extension for G.723
	public static final int RATE_24KBPS = 3; // G.723
	public static final int RATE_32KBPS = 4; // G.721
	public static final int RATE_40KBPS = 5; // G.723

	// DQLN reconstruction tables (Tables 11-14): log2 of the normalized
	// quantizer output levels.
	private static final int[] DQLN_16 = { 116, 365 };
	private static final int[] DQLN_24 = { -2048, 135, 273, 373 };
	private static final int[] DQLN_32 =
	{ 
		-2048, 4, 135, 213, 273, 323, 373, 425
	};
	private static final int[] DQLN_40 =
	{
		-2048, -66, 28, 104, 169, 224, 274, 318,
		358, 395, 429, 459, 488, 514, 539, 566
	};

	// FUNCTW: Scale factor multipliers W(I). (Pages 28-29)
	private static final int[] WI_16 = { -22, 439 };
	private static final int[] WI_24 = { -4, 30, 137, 582 };
	private static final int[] WI_32 =
	{ 
		-12, 18, 41, 64, 112, 198, 355, 1122
	};
	private static final int[] WI_40 =
	{
		14, 14, 24, 39, 40, 41, 58, 100,
		141, 179, 219, 280, 358, 440, 529, 696
	};

	// FUNCTF: F(I), fed to the short and long term averages. (Page 33)
	private static final int[] FI_16 = { 0, 7 };
	private static final int[] FI_24 = { 0, 1, 2, 7 };
	private static final int[] FI_32 = { 0, 0, 0, 1, 1, 1, 3, 7 };
	private static final int[] FI_40 =
	{ 
		0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2, 3, 4, 5, 6, 6
	};

	/**
	 * Decodes G.726 ADPCM into linear PCM_S16LE.
	 *
	 * @param data          Raw ADPCM payload (the WAV data chunk)
	 * @param sampleRate    Sample rate given by the WAV header
	 * @param channels      Number of channels. Stereo is expected to be two
	 *                      contiguous mono streams.
	 * @param bitsPerSample Code word size: 2, 3, 4 or 5 bits for
	 *                      16, 24, 32 (G.721) or 40 kbit/s respectively
	 */
	public static final byte[] decodeADPCM(byte[] data, int sampleRate, int channels, int bitsPerSample)
	{
		if (data == null) { throw new NullPointerException("data array cannot be null"); }
		if (sampleRate <= 0) { throw new IllegalArgumentException("Invalid sample rate"); }
		if (channels < 1 || channels > 2) { throw new IllegalArgumentException("Expected 1 or 2 channels"); }
		if (bitsPerSample < 2 || bitsPerSample > 5) { throw new IllegalArgumentException("G.726 sample sizes are from 2 to 5 bits large."); }

		final int[] dqln, wi, fi;
		
		switch (bitsPerSample)
		{
			case 2: dqln = DQLN_16; wi = WI_16; fi = FI_16; break;
			case 3: dqln = DQLN_24; wi = WI_24; fi = FI_24; break;
			case 4: dqln = DQLN_32; wi = WI_32; fi = FI_32; break;
			default: dqln = DQLN_40; wi = WI_40; fi = FI_40; break;
		}

		// The predictor leak is 2^-8 for all modes (Eq. 2-12A) ASIDE from
		// the 40Kbps mode, which is 2^-9 (Eq. 2-12B).
		final int bLeak = (bitsPerSample == 5) ? 9 : 8;
		
		final int codeMask = (1 << bitsPerSample) - 1;
		final int signShift = bitsPerSample - 1;

		int channelLength = data.length >> (channels - 1);
		int samplesPerChannel = ((channelLength << 3) / bitsPerSample);
		int frameSize = channels << 1;

		// Decoding is closely aligned to the official G.726 specification,
		// variables and steps below follow their naming conventions in the
		// paper in order to facilitate cross-referencing later.
		byte[] pcm = new byte[WAVTools.PCMHEADERSIZE + samplesPerChannel * frameSize];

		// Each channel is contiguous with its own independent state, so we
		// must decode channels separately, but write them as interleaved PCM
		// frames. TODO: Antex format doesn't seem to do this?
		for (int ch = 0; ch < channels; ch++)
		{
			// Decoder state, starting from the reset values in column 4 of
			// Table 6/G.726. Floating point values use the 11-bit format of
			// FLOATA/FLOATB: bit 10 = sign, bits 9..6 = exp, 5..0 = mantissa.
			
			int a1 = 0, a2 = 0; // A1, A2: pole predictor coefficients (Q14)
			int[] b = new int[6]; // B1..B6: zero predictor coefficients (Q14)
			int[] dq = { 32, 32, 32, 32, 32, 32 }; // DQ1..DQ6 (float)
			int sr1 = 32, sr2 = 32; // SR1, SR2 (float)
			int pk1 = 0, pk2 = 0; // sign bits of p(k-1), p(k-2)
			int dms = 0, dml = 0; // F(I) short/long term averages
			int ap = 0; // unlimited speed control parameter
			int yu = 544; // fast (unlocked) scale factor
			int yl = 34816; // slow (locked) scale factor
			int td = 0; // tone detect

			int input = ch * channelLength;
			int out = WAVTools.PCMHEADERSIZE + (ch << 1);
			int acc = 0, accBits = 0;

			for (int n = 0; n < samplesPerChannel; n++)
			{
				// Start by fetching the next code word I(k).
				int code;
				while (accBits < bitsPerSample)
				{
					acc |= (data[input++] & 255) << accBits;
					accBits += 8;
				}
				code = acc & codeMask;
				acc >>>= bitsPerSample;
				accBits -= bitsPerSample;
				final int dqs = code >> signShift; // IS / DQS
				final int im = (dqs != 0) ? (codeMask - code) : code; // IM

				// This is the "known state" part: FMULT and ACCUM form the
				// signal estimate from the prior coeffs and delayed signals.
				int sezi = 0;
				for (int i = 0; i < 6; i++) { sezi += fmult(b[i], dq[i]); }
				sezi = (short) sezi; // ACCUM keeps only 16 bits
				final int sez = sezi >> 1;
				final int se = ((short) (sezi + fmult(a2, sr2) + fmult(a1, sr1))) >> 1;

				// LIMA and 4.2.4 MIX: Resultant scale factor y(k).
				final int al = (ap >= 256) ? 64 : (ap >> 2);
				final int ylShifted = yl >> 6;
				final int dif = yu - ylShifted;
				final int y = ylShifted + ((dif >= 0) ? ((dif * al) >> 6) : -(((-dif) * al) >> 6));

				// RECONST, ADDA, ANTILOG: Inverse adaptive quantizer.
				final int dql = dqln[im] + (y >> 2); // 12-bit 2's complement
				int dqmag = 0;
				if (dql >= 0)
				{
					int dex = (dql >> 7) & 15;
					int dqt = 128 + (dql & 127);
					dqmag = (dqt << 7) >> (14 - dex);
				}
				final int dqSigned = (dqs != 0) ? -dqmag : dqmag;

				// TRANS: Transition from a partial band signal.
				final int ylInt = yl >> 15;
				final int ylFrac = (yl >> 10) & 31;
				final int thr = (ylInt > 9) ? (31 << 10) : ((32 + ylFrac) << ylInt);
				final int dqthr = (thr + (thr >> 1)) >> 1;
				final int tr = (td != 0 && dqmag > dqthr) ? 1 : 0;

				// FUNCTF, FILTA, FILTB: Computed averages of F(I).
				final int f = fi[im];
				dms += ((f << 9) - dms) >> 5;
				dml += ((f << 11) - dml) >> 7;

				// FUNCTW, FILTD, LIMB, FILTE: Scale factor adaptation.
				final int yut = y + (((wi[im] << 5) - y) >> 5);
				yu = (yut < 544) ? 544 : (yut > 5120) ? 5120 : yut;
				yl += yu + ((-yl) >> 6);

				// ADDC and ADDB: sign of p(k) and reconstructed signal.
				// They're 16-bit additions in the spec but we don't need to
				// worry about it on modern CPUs, casting is more expensive.
				final int dqsez = dqSigned + sez;
				final int pk0 = (dqsez < 0) ? 1 : 0;
				final boolean sigpk = (dqsez == 0);
				final int sr = dqSigned + se;

				final int sr0 = toFloat((sr < 0) ? 1 : 0, (sr < 0) ? ((-sr) & 32767) : sr);
				final int dq0 = toFloat(dqs, dqmag & 32767);

				// UPA2, LIMC, UPA1, LIMD: Used for pole predictor updates.
				int a1t, a2t;
				if (sigpk)
				{
					a2t = a2 - (a2 >> 7);
					a1t = a1 - (a1 >> 8);
				}
				else
				{
					int pks1 = pk0 ^ pk1;
					int pks2 = pk0 ^ pk2;
					int fa1 = ((a1 < -8191) ? -8191 : (a1 > 8191) ? 8191 : a1) << 2;
					int uga2b = ((pks2 == 0) ? 16384 : -16384) + ((pks1 != 0) ? fa1 : -fa1);
					a2t = a2 + (uga2b >> 7) - (a2 >> 7);
					a1t = a1 + ((pks1 == 0) ? 192 : -192) - (a1 >> 8);
				}
				final int a2p = (a2t > 12288) ? 12288 : (a2t < -12288) ? -12288 : a2t;
				final int a1ul = 15360 - a2p;
				final int a1p = (a1t > a1ul) ? a1ul : (a1t < -a1ul) ? -a1ul : a1t;

				// TONE: Used for partial band signal detection.
				final int tdp = (a2p < -11776) ? 1 : 0;

				// Use TRIGB on the coefficients and tone detector, TRIGA on
				// speed control; Otherwise, XOR + UPB, SUBTC + FILTC.
				if (tr != 0)
				{
					a1 = 0;
					a2 = 0;
					for (int i = 0; i < 6; i++) { b[i] = 0; }
					td = 0;
					ap = 256;
				}
				else
				{
					a1 = a1p;
					a2 = a2p;
					if (dqmag != 0)
					{
						for (int i = 0; i < 6; i++)
						{
							int ugb = (((dq[i] >> 10) ^ dqs) == 0) ? 128 : -128;
							b[i] = (short) (b[i] + ugb - (b[i] >> bLeak));
						}
					}
					else
					{
						for (int i = 0; i < 6; i++) { b[i] = (short) (b[i] - (b[i] >> bLeak)); }
					}
					td = tdp;

					int difm = (dms << 2) - dml;
					if (difm < 0) { difm = -difm; }
					int ax = (y >= 1536 && difm < (dml >> 3) && tdp == 0) ? 0 : 1;
					ap += ((ax << 9) - ap) >> 4;
				}

				// DELAY blocks.
				for (int i = 5; i > 0; i--) { dq[i] = dq[i - 1]; }
				dq[0] = dq0;
				sr2 = sr1;
				sr1 = sr0;
				pk2 = pk1;
				pk1 = pk0;

				// Right now the generated sample is 14-bit, so we follow the
				// paper and saturate it to that range, then expand to 16-bit.
				int sample = ((sr > 8191) ? 8191 : (sr < -8192) ? -8192 : sr) << 2;
				pcm[out] = (byte) sample;
				pcm[out + 1] = (byte) (sample >> 8);
				out += frameSize;
			}
		}

		return WAVTools.upsample(pcm, sampleRate, WAVTools.hostSampleRate,
			(short) channels, (short) 16, pcm.length);
	}

	// FLOATA/FLOATB (pages 39-40): Sign + 15-bit magnitude to G.726's 11-bit
	// float format. 
	private static final int toFloat(int sign, int mag)
	{
		if (mag == 0) { return (sign << 10) | 32; }
		int exp = 32 - Integer.numberOfLeadingZeros(mag);
		return (sign << 10) | (exp << 6) | ((mag << 6) >> exp);
	}

	// FMULT (Page 41): Multiplies a 16-bit 2's complement predictor
	// coefficient (An or Bn) with a delayed signal in float format
	// (SRn or DQn) and returns the 16-bit 2's complement partial product
	// (WAn or WBn). 
	private static final int fmult(int an, int srn)
	{
		int anS = (an < 0) ? 1 : 0;
		int anMag = (anS != 0) ? ((-(an >> 2)) & 8191) : (an >> 2);
		int anExp, anMant;
		if (anMag == 0) { anExp = 0; anMant = 32; }
		else
		{
			anExp = 32 - Integer.numberOfLeadingZeros(anMag);
			anMant = (anMag << 6) >> anExp;
		}

		int wExp = ((srn >> 6) & 15) + anExp;
		int wMant = ((srn & 63) * anMant + 48) >> 4;
		int wMag = (wExp <= 26) ? ((wMant << 7) >> (26 - wExp))
			: (((wMant << 7) << (wExp - 26)) & 32767);

		return (((srn >> 10) ^ anS) != 0) ? -wMag : wMag;
	}
}
