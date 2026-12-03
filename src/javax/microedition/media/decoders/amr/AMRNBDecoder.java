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

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Arrays;

import javax.microedition.media.decoders.WAVTools;

import org.recompile.mobile.Mobile;

public final class AMRNBDecoder
{
	/* Debug strings for AMR frame types. */
	private static final String[] ftString = {"4.75 Kbps", "5.15 Kbps",
		"5.90 Kbps", "6.70 Kbps", "7.40 Kbps", "7.95 Kbps", "10.2 Kbps",
		"12.2 Kbps", "AMR SID (Unsupported)", "GSM-EFR SID (Unsupported)",
		"TDMA-EFR SID (Unsupported)", "PDC-EFR SID (Unsupported)", "Reserved",
		"Reserved", "Reserved", "No data"};
	
	/* Buffer for payload bits converted to ETS, which the decoder needs. */
	private static final short[] serialBuf = new short[AMRNBConstants.MAX_SERIAL_BITS];

	/* Quantized parameter vector. Mode-specific and used for frame decode. */
	private static final short[] paramBuf = new short[AMRNBConstants.MAX_PARAMS];

	/* Decoder state. AMR is a bit like ADPCM in how it reuses prior data. */
	private static AMRFrameDecoder.State state;
	
	/**
	 * Decodes an AMR-NB stream into mono PCM16LE at 8000 Hz. Decoding stops at
	 * the synthesis stage as opposed to opencore, which applies a post-filter,
	 * high-pass/level post-processing, and 13-bit truncation. Those were
	 * deemed not important for an initial implementation, and the code is
	 * smaller thanks to it.
	 * 
	 * Also, only speech frames (AMR Formats 0 to 7) are supported. DTX files
	 * (format 8+ SID / format 15 no-data) are rejected entirely. This is due
	 * to the assumption that only pre-recorded .amr files will pass through
	 * this decoder, of which no DTX SID or NO-DATA frames are present.
	 */
	public static synchronized InputStream decode(byte[] amrData)
	{
		state = new AMRFrameDecoder.State();
		// Skip the '#!AMR\n' header. We know this is AMR in advance.
		int frameOff = 6;
		int frameCount = 0;
		int scanPos = frameOff;

		Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " +"-------------------------- AMR FRAME HEADERS --------------------------");

		// To start things off, we run through the stream just to check frame
		// sizes and use it to allocate the decode array in advance (taking
		// a page off of opencore, as doing this is faster than decoding frame
		// by frame in-place and then stitching everything together with more
		// allocations).
		while (scanPos + 1 <= amrData.length)
		{
			int toc = amrData[scanPos] & 0xff;
			int ft = (toc >> 3) & 0x0f;
			int fqi = (toc >> 2) & 0x01;
		
			if (ft > AMRNBConstants.AMR122)
			{
				throw new IllegalArgumentException(
					"unsupported AMR frame type " + ft
					+ " (DTX/reserved frames are not supported;"
					+ " only plain speech frames FT 0..7 can be decoded)");
			}
		
			// payload bytes + 1 Table of Contents byte
			int frameSize = AMRNBPrecalcTables.wmfFrameBytesByMode[ft] + 1;
			if (scanPos + frameSize > amrData.length) { break; }

			Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " + "AMR Frame (" + (frameCount+1) + "):");
			Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " + "    Offset: " + scanPos + " Bytes.");
			Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " + "    Size: " + frameSize + " Bytes.");
			Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " + "    Frame Type: " + ftString[ft]);
			Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " + "    Frame Quality: " + (fqi == 1 ? "Good" : "Bad"));
		
			scanPos += frameSize;
			frameCount++;
		}

		// FRAME_SIZE * 2 because AMR decodes to 16-bit samples.
		byte[] pcm = new byte[frameCount * (AMRNBConstants.FRAME_SIZE << 1)];

		// Go through the file again, this time, to actually decode it.
		int pcmPos = 0;
		while (frameOff + 1 <= amrData.length)
		{
			int ft = (amrData[frameOff] >> 3) & 0x0f;
			int frameSize = AMRNBPrecalcTables.wmfFrameBytesByMode[ft] + 1;
			if (frameOff + frameSize > amrData.length) { break; }
			
			decodeFrame(state, amrData, frameOff, pcm, pcmPos);
			pcmPos += 2 * AMRNBConstants.FRAME_SIZE;
			frameOff += frameSize;
		}

		Mobile.log(Mobile.LOG_DEBUG, AMRNBDecoder.class.getPackage().getName() + "." + AMRNBDecoder.class.getSimpleName() + ": " +"Reached end of AMR-NB decoding.");
		
		// AMR-NB is fixed at Mono/8KHz, so we decode to Mono/8KHz as well.
		return new ByteArrayInputStream(WAVTools.upsample(pcm, 8000, WAVTools.hostSampleRate, (short) 1, (short) 16, pcm.length));
	}
	
	public static void decodeFrame(AMRFrameDecoder.State state, byte[] amr,
		int offset, byte[] pcmOut, int pcmByteOff)
	{
		final int ft = (amr[offset] >> 3) & 0x0f;

		// We're using opencore's generated tables for bit values and their
		// reordered values, thus we don't need to zero-fill serialBuf on each
		// frame, just throw it into the decoder right away.

		// The AMR payload arrives in packed order, so first, reorder it to
		// the ETS order that the decoder expects. Bits are read MSB-first.
		final short[] reorder = AMRNBPrecalcBitsTables.reorderedBits[ft];
		for (int i = AMRNBPrecalcBitsTables.numOfBits[ft] - 1; i >= 0; i--)
		{
			serialBuf[reorder[i]] =
				(short) ((amr[(offset + 1) + (i >> 3)] >> (~i & 0x7)) & 0x01);
		}

		// Following opencore-amr, we then convert the ETS bits into a
		// mode-specific quantized parameter vector. In 12.2Kbps mode, for
		// example, the vector contains 5 LSF indices, 4 pitch-lag indices,
		// 10 pulse/pattern indices, the pitch gain, and the code gain of said
		// mode.
		int pBits = 0;
		final byte[] bitno = AMRNBPrecalcBitsTables.bitVals[ft];
		for (int i = 0; i < AMRNBPrecalcTables.frameParamNum[ft]; i++)
		{
			int value = 0;
			for (int j = 0; j < bitno[i]; j++)
			{
				value <<= 1;
				value |= serialBuf[pBits + j];
			}
			paramBuf[i] = (short) value;
			pBits += bitno[i];
		}

		// With all parameters in place, we can now properly decode the frame.
		AMRFrameDecoder.synthesizeFrame(state, ft, paramBuf, pcmOut, pcmByteOff);

		// Frame is decoded, but since we don't do 13bit truncation or any
		// post-processing, the resulting samples are quieter than opencore, so
		// manually scale them to 16bit for proper volume.
		// 
		// NOTE: This CANNOT be done in-place for each sample in
		// synthesisFilter() because prior samples are fed back to the decoder.
		for (int i = pcmByteOff; i < pcmByteOff +
			(AMRNBConstants.FRAME_SIZE << 1); i += 2)
		{
			int s = AMRNBOperations.read16LE(pcmOut, i) << 1;
			if (s > 32767) { s = 32767; }
			else if (s < -32768) { s = -32768; }
			
			AMRNBOperations.write16LE(pcmOut, i, s);
		}
	}
}

final class Filtering
{
	// Oversampling factor (works in 1/6th resolution)
	public static final byte OVERSAMPLE_MAX = 6;
	
	// Last tap index of the interpolation filter half-bands
	public static final byte INTERP10 = AMRNBConstants.INTERP_FILTER_SIZE - 1;

	private static final short[] synthScratch = new short[2 * AMRNBConstants.LP_ORDER];
	private static final short[] interpCoeffBuf = new short[INTERP10 << 1];

	public static void synthesisFilter(short[] lpc, int lpcOff, short[] exc,
		byte[] pcm, int pcmByteOff, int sampleCount, short[] mem)
	{
		int evenAcc, oddAcc;
		int sample;
		final short[] historyBuf = synthScratch;

		System.arraycopy(mem, 0, historyBuf, 0, AMRNBConstants.LP_ORDER);
		int memIdx = AMRNBConstants.LP_ORDER;

		int yByteIdx = pcmByteOff;
		int xIdx = 0;
		int memReadIdx = memIdx - 1;

		// First LP_ORDER/2 output pairs: history comes from mem[], results are
		// also appended to historyBuf so the second phase can read them back.
		for (int i = AMRNBConstants.LP_ORDER >> 1; i != 0; i--)
		{
			int aIdx = lpcOff;
			evenAcc = 0x00000800 + exc[xIdx++] * lpc[aIdx];
			oddAcc = 0x00000800 + exc[xIdx++] * lpc[aIdx++];
			evenAcc -= lpc[aIdx++] * historyBuf[memReadIdx];

			for (int j = (AMRNBConstants.LP_ORDER >> 1) - 2; j != 0; j--)
			{
				oddAcc -= lpc[aIdx] * historyBuf[memReadIdx--];
				evenAcc -= lpc[aIdx++] * historyBuf[memReadIdx];
				oddAcc -= lpc[aIdx] * historyBuf[memReadIdx--];
				evenAcc -= lpc[aIdx++] * historyBuf[memReadIdx];
				oddAcc -= lpc[aIdx] * historyBuf[memReadIdx--];
				evenAcc -= lpc[aIdx++] * historyBuf[memReadIdx];
			}

			sample = saturateSynthSample(evenAcc);
			oddAcc -= lpc[lpcOff + 1] * sample;
			historyBuf[memIdx++] = (short) sample;
			AMRNBOperations.write16LE(pcm, yByteIdx, sample);
			yByteIdx += 2;
			memReadIdx = memIdx;

			sample = saturateSynthSample(oddAcc);
			historyBuf[memIdx++] = (short) sample;
			AMRNBOperations.write16LE(pcm, yByteIdx, sample);
			yByteIdx += 2;
		}

		// Remaining samples: history is read back from pcm[] itself.
		int yReadByteIdx = pcmByteOff + 2 * (AMRNBConstants.LP_ORDER - 1);
		for (int i = (sampleCount - AMRNBConstants.LP_ORDER) >> 1; i != 0; i--)
		{
			int aIdx = lpcOff;
			evenAcc = 0x00000800 + exc[xIdx++] * lpc[aIdx];
			oddAcc = 0x00000800 + exc[xIdx++] * lpc[aIdx++];
			evenAcc -= lpc[aIdx++] * AMRNBOperations.read16LE(pcm, yReadByteIdx);

			for (int j = (AMRNBConstants.LP_ORDER >> 1) - 2; j != 0; j--)
			{
				oddAcc -= lpc[aIdx] * AMRNBOperations.read16LE(pcm, yReadByteIdx);
				yReadByteIdx -= 2;
				evenAcc -= lpc[aIdx++] * AMRNBOperations.read16LE(pcm, yReadByteIdx);
				oddAcc -= lpc[aIdx] * AMRNBOperations.read16LE(pcm, yReadByteIdx);
				yReadByteIdx -= 2;
				evenAcc -= lpc[aIdx++] * AMRNBOperations.read16LE(pcm, yReadByteIdx);
				oddAcc -= lpc[aIdx] * AMRNBOperations.read16LE(pcm, yReadByteIdx);
				yReadByteIdx -= 2;
				evenAcc -= lpc[aIdx++] * AMRNBOperations.read16LE(pcm, yReadByteIdx);
			}

			sample = saturateSynthSample(evenAcc);
			oddAcc -= lpc[lpcOff + 1] * sample;

			AMRNBOperations.write16LE(pcm, yByteIdx, sample);
			yByteIdx += 2;
			yReadByteIdx = yByteIdx;

			AMRNBOperations.write16LE(pcm, yByteIdx, saturateSynthSample(oddAcc));
			yByteIdx += 2;
		}
	}

	// Saturates a sample into 16-bit bounds in the same way opencore does.
	private static int saturateSynthSample(int acc)
	{
		if (((acc + 134217728L) & 0xffffffffL) < 0x0fffffffL)
		{
			return (short) (acc >> 12);
		}
		return acc > 0x07ffffff ? AMRNBOperations.MAX_16 : AMRNBOperations.MIN_16;
	}

	// Adaptive codebook (long-term prediction) fill.
	public static void predictAdaptiveCodebook(short[] exc, int excOff,
		int pitchLag, int fracLag, int subframeLen, boolean oneThirdRes)
	{
		final short[] coeffs = interpCoeffBuf;
		int histIdx = excOff - pitchLag;

		fracLag = -fracLag;

		// If it's 1/3th res, scale it to 1/6th
		if (oneThirdRes) { fracLag <<= 1; }
		
		if (fracLag < 0)
		{
			fracLag += OVERSAMPLE_MAX;
			histIdx--;
		}

		final int oddCoefBase = OVERSAMPLE_MAX - fracLag;
		int coefIdx = 0;
		int step = 0;

		for (int i = INTERP10 >> 1; i > 0; i--)
		{
			coeffs[coefIdx++] = AMRNBPrecalcTables.ltpInterpCoeffs6[fracLag + step];
			coeffs[coefIdx++] = AMRNBPrecalcTables.ltpInterpCoeffs6[oddCoefBase + step];
			step += OVERSAMPLE_MAX;
			coeffs[coefIdx++] = AMRNBPrecalcTables.ltpInterpCoeffs6[fracLag + step];
			coeffs[coefIdx++] = AMRNBPrecalcTables.ltpInterpCoeffs6[oddCoefBase + step];
			step += OVERSAMPLE_MAX;
		}

		for (int j = subframeLen >> 1; j != 0; j--)
		{
			histIdx++;
			int upIdx = histIdx;
			int downIdx = histIdx++;
			int evenAcc = 0x00004000;
			int oddAcc = 0x00004000;
			coefIdx = 0;

			for (int i = INTERP10 >> 1; i > 0; i--)
			{
				oddAcc += exc[downIdx--] * coeffs[coefIdx];
				evenAcc += exc[downIdx] * coeffs[coefIdx++];
				evenAcc += exc[upIdx++] * coeffs[coefIdx];
				oddAcc += exc[upIdx] * coeffs[coefIdx++];
				oddAcc += exc[downIdx--] * coeffs[coefIdx];
				evenAcc += exc[downIdx] * coeffs[coefIdx++];
				evenAcc += exc[upIdx++] * coeffs[coefIdx];
				oddAcc += exc[upIdx] * coeffs[coefIdx++];
			}
			exc[excOff++] = (short) (evenAcc >> 15);
			exc[excOff++] = (short) (oddAcc >> 15);
		}
	}
}

// Contains conversions between LSF, LSP and LPC maths, mostly ported directly
// from opencore-amr.
final class LSPFuncs
{
	private static final int[] f1Pol = new int[6];
	private static final int[] f2Pol = new int[6];

	// Ported directly from opencore, builds the LSP equations.
	private static void buildLspPolynomials(short[] lsp, int lspOff, int[] f)
	{
		int fi = 0;
		int li = lspOff;
		f[fi++] = 0x01000000;
		f[fi++] = -lsp[li++] << 10;
		li++;
		for (int i = 2; i <= 5; i++)
		{
			f[fi] = f[fi - 2];
			for (int j = 1; j < i; j++)
			{
				int hi = (short) (f[fi - 1] >> 16);
				int lo = (short) ((f[fi - 1] >> 1) - (hi << 15));
				int t0 = hi * lsp[li] + ((lo * lsp[li]) >> 15);
				f[fi] = f[fi] + f[fi - 2] - (t0 << 2);
				fi--;
			}
			f[fi] -= lsp[li++] << 10;
			fi += i;
			li++;
		}
	}

	// Ported directly from opencore, converts LSP coefficients to LPC ones in
	// Q12 notation.
	public static void lspToLpc(short[] lsp, int lspOff, short[] a, int aOff)
	{
		final int[] f1 = f1Pol;
		final int[] f2 = f2Pol;
		buildLspPolynomials(lsp, lspOff, f1);
		buildLspPolynomials(lsp, lspOff + 1, f2);

		for (int i = 5; i > 0; i--)
		{
			f1[i] += f1[i - 1];
			f2[i] -= f2[i - 1];
		}

		a[aOff] = 4096;
		for (int i = 1, j = 10; i <= 5; i++, j--)
		{
			int t0 = f1[i] + f2[i] + (1 << 12);
			int t1 = f1[i] - f2[i] + (1 << 12);
			a[aOff + i] = (short) (t0 >> 13);
			a[aOff + j] = (short) (t1 >> 13);
		}
	}

	// Ported from opencore, converts dequantized LSF coefficients into LSPs.
	public static void lsfToLsp(short[] lsf, int lsfOff, short[] lsp, int lspOff, int m)
	{
		for (int i = 0; i < m; i++)
		{
			final int ind = lsf[lsfOff + i] >> 8;
			final int offset = lsf[lsfOff + i] & 0x00ff;
			final int L_tmp = ((AMRNBPrecalcTables.cosLspTable[ind + 1] - AMRNBPrecalcTables.cosLspTable[ind]) * offset) >> 8;
			lsp[lspOff + i] = (short) (AMRNBPrecalcTables.cosLspTable[ind] + (short) L_tmp);
		}
	}

	// Also from opencore. Forces the minimum LSF spacing value in order to
	// keep the synthesis filter stable.
	public static void enforceLsfSpacing(short[] lsf, int lsfOff, int minDist, int n)
	{
		int lsfMin = minDist;
		for (int i = 0; i < n; i++)
		{
			int idx = lsfOff + i;
			if (lsf[idx] < lsfMin)
			{
				lsf[idx] = (short) lsfMin;
				lsfMin = (short) (lsfMin + minDist);
			}
			else { lsfMin = (short) (lsf[idx] + minDist); }
		}
	}
}

// Codebook-gain prediction state machine, ported from opencore-amr.
final class CBGainPrediction
{
	public static final byte NPRED = 4;
	public static final int MEAN_ENER_MR122 = 783741;
	public static final short MIN_ENERGY = -14336;
	public static final short MIN_ENERGY_MR122 = -2381;
	public static final short[] pred = { 5571, 4751, 2785, 1556 };
	public static final short[] pred_MR122 = { 44, 37, 22, 12 };
	private static final short[] scratchExp = new short[1];
	private static final short[] scratchFrac = new short[1];

	public static final class State
	{
		public final short[] pastQuantEnergy = new short[NPRED];
		public final short[] pastQuantEnergy122 = new short[NPRED];

		public State()
		{ 
			Arrays.fill(pastQuantEnergy, (short) MIN_ENERGY);
			Arrays.fill(pastQuantEnergy122, (short) MIN_ENERGY_MR122);
		}
	}

	public static void predictCodeGain(State state, int mode, short[] innovation, int innovOff,
		short[] gainExp, short[] gainFrac, short[] energyExp, short[] energyFrac)
	{
		int codeEnergy = 0;
		for (int i = 0; i < AMRNBConstants.SUBF_SIZE; i += 4)
		{
			int v0 = innovation[innovOff + i];
			int v1 = innovation[innovOff + i + 1];
			int v2 = innovation[innovOff + i + 2];
			int v3 = innovation[innovOff + i + 3];
			codeEnergy += ((v0 * v0) >> 3) + ((v1 * v1) >> 3) + ((v2 * v2) >> 3) + ((v3 * v3) >> 3);
		}
		
		codeEnergy <<= 4;
		if (codeEnergy < 0) { codeEnergy = AMRNBOperations.MAX_32; }

		if (mode == AMRNBConstants.AMR122)
		{
			codeEnergy = (AMRNBOperations.round16(codeEnergy) * 26214) << 1;
			AMRNBOperations.log2(codeEnergy, scratchExp, scratchFrac);
			int tmp1 = (scratchExp[0] - 30) << 16;
			codeEnergy = tmp1 + (scratchFrac[0] << 1);

			int predEnergy = MEAN_ENER_MR122;
			for (int i = 0; i < NPRED; i++)
			{
				predEnergy = AMRNBOperations.add32(predEnergy, (state.pastQuantEnergy122[i] * pred_MR122[i]) << 1);
			}

			tmp1 = AMRNBOperations.sub32(predEnergy, codeEnergy);
			gainExp[0] = (short) (tmp1 >> 17);
			int tmp2 = gainExp[0] << 15;
			gainFrac[0] = (short) ((tmp1 >> 2) - tmp2);
		}
		else
		{
			int codeExp = AMRNBOperations.norm32(codeEnergy);
			codeEnergy = AMRNBOperations.shiftLeft32(codeEnergy, codeExp);
			AMRNBOperations.log2Norm(codeEnergy, codeExp, scratchExp, scratchFrac);

			int tmp2 = (scratchExp[0] * -24660) << 1;
			int L_tmp = (scratchFrac[0] * -24660) >> 15;
			if ((L_tmp & 0x00010000) != 0) { L_tmp |= 0xffff0000; }
			
			L_tmp = AMRNBOperations.add32(L_tmp << 1, tmp2);

			if (mode == AMRNBConstants.AMR795)
			{
				if (energyFrac != null) { energyFrac[0] = (short) (codeEnergy >> 16); }
				
				if (energyExp != null) { energyExp[0] = (short) (-11 - codeExp); }
				
				tmp2 = 17062 << 7;
			}
			else if (mode == AMRNBConstants.AMR74) { tmp2 = 32588 << 6; }
			else if (mode == AMRNBConstants.AMR67) { tmp2 = 32268 << 6; }
			// AMR102, AMR59, AMR515, AMR475...
			else { tmp2 = 16678 << 7; }
			
			L_tmp = AMRNBOperations.add32(L_tmp, tmp2);

			if (L_tmp > 0x001fffff) { L_tmp = AMRNBOperations.MAX_32; }
			else if (L_tmp < -2097152) { L_tmp = AMRNBOperations.MIN_32; }
			else { L_tmp <<= 10; }

			for (int i = 0; i < NPRED; i++)
			{
				L_tmp = AMRNBOperations.add32(L_tmp, (pred[i] * state.pastQuantEnergy[i]) << 1);
			}

			int baseGain = (short) (L_tmp >> 16);
			int scale = (mode == AMRNBConstants.AMR74) ? 5439 : 5443;
			L_tmp = ((baseGain * scale) << 1) >> 8;

			gainExp[0] = (short) (L_tmp >> 16);
			int tmp1 = L_tmp >> 1;
			tmp2 = gainExp[0] << 15;
			gainFrac[0] = (short) AMRNBOperations.sub32(tmp1, tmp2);
		}
	}

	public static void updateGainPredictor(State state, int quantEnergy122, int quantEnergy)
	{
		for (int i = NPRED - 1; i > 0; i--)
		{
			state.pastQuantEnergy[i] = state.pastQuantEnergy[i - 1];
			state.pastQuantEnergy122[i] = state.pastQuantEnergy122[i - 1];
		}
		
		state.pastQuantEnergy122[0] = (short) quantEnergy122;
		state.pastQuantEnergy[0] = (short) quantEnergy;
	}
}

// In-Synthesis Gain Control, ported from opencore-amr.
final class GainControl
{
	private static int coarseEnergy(short[] input, int inOff, int length)
	{
		int s = 0;
		for (int i = 0; i < length; i++)
		{
			int v = input[inOff + i] >> 2;
			s = AMRNBOperations.mulAcc32(s, v, v);
		}
		return s;
	}

	private static int exactEnergy(short[] input, int inOff, int length)
	{
		int s = 0;
		for (int i = 0; i < length; i++)
		{
			short v = input[inOff + i];
			s = AMRNBOperations.mulAcc32(s, v, v);
		}
		if (s != AMRNBOperations.MAX_32) { return s >> 4; }
		
		return coarseEnergy(input, inOff, length);
	}

	public static void agc2(short[] target, int targetOff, short[] scaled,
		int scaledOff, int length)
	{
		int s = exactEnergy(scaled, scaledOff, length);
		if (s == 0) { return; }
		
		int exp = (short) (AMRNBOperations.norm32(s) - 1);
		int tmp = AMRNBOperations.shiftLeft32(s, exp);
		int scaledEnergy = AMRNBOperations.round16(tmp);

		int gain;
		s = exactEnergy(target, targetOff, length);
		if (s == 0) { gain = 0; }
		else
		{
			int i = AMRNBOperations.norm32(s);
			tmp = AMRNBOperations.shiftLeft32(s, i);
			int targetEnergy = AMRNBOperations.round16(tmp);
			exp = (short) (exp - i);

			s = AMRNBOperations.div16(scaledEnergy, targetEnergy);
			if (s > 0x00ffffff) { s = AMRNBOperations.MAX_32; }
			else if (s < -16777216) { s = AMRNBOperations.MIN_32; }
			else { s <<= 7; }

			s = AMRNBOperations.shiftRight32(s, exp);
			s = AMRNBOperations.invSqrt(s);

			if (s > 0x003fffff) { tmp = AMRNBOperations.MAX_32; }
			else if (s < -4194304) { tmp = AMRNBOperations.MIN_32; }
			else { tmp = s << 9; }
			
			gain = AMRNBOperations.round16(tmp);
		}

		for (int i = length - 1; i >= 0; i--)
		{
			tmp = AMRNBOperations.mult32(scaled[scaledOff + i], gain);
			if (tmp > 0x0fffffff) { scaled[scaledOff + i] = AMRNBOperations.MAX_16; }
			else if (tmp < -268435456) { scaled[scaledOff + i] = AMRNBOperations.MIN_16; }
			else { scaled[scaledOff + i] = (short) (tmp >> 13); }
		}
	}
}

// Codebook Gain-Averaging, ported from opencore.
final class GainAveraging
{
	public static final byte L_CBGAINHIST = 7;

	private static final short[] lsfRatioBuf = new short[AMRNBConstants.LP_ORDER];

	public static final class State
	{
		public final short[] cbGainHistory = new short[L_CBGAINHIST];
		public int hangVar;
		public int hangCount;

		public State()
		{
			Arrays.fill(cbGainHistory, (short) 0);
			this.hangVar = 0;
			this.hangCount = 0;
		}
	}

	public static int averageCodeGain(State state, int mode, int codeGain,
		short[] lsf, int lsfOff, short[] lsfMean, int lsfMeanOff)
	{
		int mixedGain = codeGain;

		System.arraycopy(state.cbGainHistory, 1, state.cbGainHistory, 0, L_CBGAINHIST - 1);
		state.cbGainHistory[L_CBGAINHIST - 1] = (short) codeGain;

		int lspDiff = 0;
		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			int sub = AMRNBOperations.sub16(lsfMean[lsfMeanOff + i], lsf[lsfOff + i]);
			int tmp1 = (short) (sub - (sub < 0 ? 1 : 0));
			tmp1 ^= tmp1 >> 15;
			int shift1 = (short) (AMRNBOperations.norm16(tmp1) - 1);
			tmp1 = AMRNBOperations.shiftLeft16(tmp1, shift1);
			int shift2 = AMRNBOperations.norm16(lsfMean[lsfMeanOff + i]);
			int tmp2 = AMRNBOperations.shiftLeft16(lsfMean[lsfMeanOff + i], shift2);
			lsfRatioBuf[i] = (short) AMRNBOperations.div16(tmp1, tmp2);
			int shift = (short) (2 + shift1 - shift2);
			
			if (shift >= 0) { lsfRatioBuf[i] = (short) AMRNBOperations.shiftRight16(lsfRatioBuf[i], shift); }
			else { lsfRatioBuf[i] = (short) AMRNBOperations.shiftLeft16(lsfRatioBuf[i], AMRNBOperations.negate16(shift)); }
			lspDiff = AMRNBOperations.add16(lspDiff, lsfRatioBuf[i]);
		}

		state.hangVar = (lspDiff > 5325) ? state.hangVar + 1 : 0;
		if (state.hangVar > 10) { state.hangCount = 0; }

		if (mode <= AMRNBConstants.AMR67 || mode == AMRNBConstants.AMR102)
		{
			int tmpDiff = (short) (lspDiff - 3277);
			int tmp1 = Math.max(tmpDiff, 0);
			int mixWeight = (tmp1 > 2048) ? 8192 : AMRNBOperations.shiftLeft16(tmp1, 2);

			if (state.hangCount < 40 || lspDiff > 5325) { mixWeight = 8192; }

			int acc = AMRNBOperations.mult32(6554, state.cbGainHistory[2]);
			for (int i = 3; i < L_CBGAINHIST; i++)
			{
				acc = AMRNBOperations.mulAcc32(acc, 6554, state.cbGainHistory[i]);
			}
			int meanGain = AMRNBOperations.round16(acc);

			acc = AMRNBOperations.mult32(mixWeight, mixedGain);
			acc = AMRNBOperations.mulAcc32(acc, 8192, meanGain);
			acc = AMRNBOperations.mulSub32(acc, mixWeight, meanGain);
			mixedGain = AMRNBOperations.round16(AMRNBOperations.shiftLeft32(acc, 2));
		}

		state.hangCount += 1;
		return mixedGain;
	}
}

// LSP Averaging, ported from opencore.
final class LSPAveraging
{
	public static final short EXPCONST = 5243;

	public static final class LspAvgState
	{
		public final short[] lspMean = new short[AMRNBConstants.LP_ORDER];

		public LspAvgState()
		{
			System.arraycopy(AMRNBPrecalcRateLSFTables.lsfMeanAMR122, 0, lspMean, 0, AMRNBConstants.LP_ORDER);
		}
	}

	public static void averageLsp(LspAvgState state, short[] lsf, int lsfOff)
	{
		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			int L_tmp = state.lspMean[i] << 16;
			L_tmp = AMRNBOperations.mulSub32(L_tmp, EXPCONST, state.lspMean[i]);
			L_tmp = AMRNBOperations.mulAcc32(L_tmp, EXPCONST, lsf[lsfOff + i]);
			state.lspMean[i] = (short) AMRNBOperations.round16(L_tmp);
		}
	}
}

// LSF dequantization, ported from opencore-amr.
final class LSFDequantization
{
	public static final short CODEBOOK1_SIZE = 256;
	public static final short CODEBOOK2_SIZE = 512;
	public static final short CODEBOOK3_SIZE = 512;
	public static final short CODEBOOK_AMR515_SIZE = 128;
	public static final short CODEBOOK_AMR795_SIZE = 512;

	private static final short[] resBuf3 = new short[AMRNBConstants.LP_ORDER];
	private static final short[] quantBuf3 = new short[AMRNBConstants.LP_ORDER];
	private static final short[] res1Buf5 = new short[AMRNBConstants.LP_ORDER];
	private static final short[] res2Buf5 = new short[AMRNBConstants.LP_ORDER];
	private static final short[] quant1Buf5 = new short[AMRNBConstants.LP_ORDER];
	private static final short[] quant2Buf5 = new short[AMRNBConstants.LP_ORDER];

	public static final class State
	{
		public final short[] pastResidual = new short[AMRNBConstants.LP_ORDER];
		public final short[] pastLsf = new short[AMRNBConstants.LP_ORDER];

		public State()
		{
			Arrays.fill(pastResidual, (short) 0);
			System.arraycopy(AMRNBPrecalcRateLSFTables.lsfMeanAMR122, 0, pastLsf, 0, AMRNBConstants.LP_ORDER);
		}
	}
	
	public static void dequantizeLsf3(State state, int mode, short[] indices,
		int indicesOff, short[] lsp1_q, int lsp1_qOff)
	{
		final short[] residual = resBuf3;
		final short[] quantized = quantBuf3;
		final int maxEntry2 = (CODEBOOK2_SIZE - 1) * 3;
		int maxEntry1;
		int maxEntry3;
		short[] codebook1;
		short[] codebook3;
		final short[] codebook2 = AMRNBPrecalcLSFTables.codebook2Lsf3;

		if (mode == AMRNBConstants.AMR475 || mode == AMRNBConstants.AMR515)
		{
			codebook1 = AMRNBPrecalcLSFTables.codebook1Lsf3;
			codebook3 = AMRNBPrecalcRateLSFTables.lsfCodebook3AMR515;
			maxEntry1 = (CODEBOOK1_SIZE - 1) * 3;
			maxEntry3 = (CODEBOOK_AMR515_SIZE - 1) * 4;
		}
		else if (mode == AMRNBConstants.AMR795)
		{
			codebook1 = AMRNBPrecalcRateLSFTables.lsfCodebook1AMR795;
			codebook3 = AMRNBPrecalcLSFTables.codebook3Lsf3;
			maxEntry1 = (CODEBOOK_AMR795_SIZE - 1) * 3;
			maxEntry3 = (CODEBOOK3_SIZE - 1) * 4;
		}
		else
		{
			codebook1 = AMRNBPrecalcLSFTables.codebook1Lsf3;
			codebook3 = AMRNBPrecalcLSFTables.codebook3Lsf3;
			maxEntry1 = (CODEBOOK1_SIZE - 1) * 3;
			maxEntry3 = (CODEBOOK3_SIZE - 1) * 4;
		}

		int paramPos = indicesOff;
		int idx = indices[paramPos++];
		int temp = Math.min(idx + (idx << 1), maxEntry1);
		residual[0] = codebook1[temp];
		residual[1] = codebook1[temp + 1];
		residual[2] = codebook1[temp + 2];

		idx = indices[paramPos++];
		if (mode == AMRNBConstants.AMR475 || mode == AMRNBConstants.AMR515)
		{
			idx <<= 1;
		}
		
		temp = Math.min(idx + (idx << 1), maxEntry2);
		residual[3] = codebook2[temp];
		residual[4] = codebook2[temp + 1];
		residual[5] = codebook2[temp + 2];

		idx = indices[paramPos];
		temp = Math.min(idx << 2, maxEntry3);
		residual[6] = codebook3[temp];
		residual[7] = codebook3[temp + 1];
		residual[8] = codebook3[temp + 2];
		residual[9] = codebook3[temp + 3];

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			temp = AMRNBOperations.mult16(state.pastResidual[i], AMRNBPrecalcTables.lsfPredFactors3[i]);
			temp = AMRNBOperations.add16(AMRNBPrecalcRateLSFTables.lsfMean3[i], temp);
			quantized[i] = (short) AMRNBOperations.add16(residual[i], temp);
			state.pastResidual[i] = residual[i];
		}

		LSPFuncs.enforceLsfSpacing(quantized, 0, AMRNBConstants.LSF_SPACE, AMRNBConstants.LP_ORDER);
		System.arraycopy(quantized, 0, state.pastLsf, 0, AMRNBConstants.LP_ORDER);
		LSPFuncs.lsfToLsp(quantized, 0, lsp1_q, lsp1_qOff, AMRNBConstants.LP_ORDER);
	}

	public static void dequantizeLsf5(State state, short[] indices, int indicesOff,
		short[] lsp1_q, int lsp1_qOff, short[] lsp2_q, int lsp2_qOff)
	{
		final short[] residual1 = res1Buf5;
		final short[] residual2 = res2Buf5;
		final short[] quantized1 = quant1Buf5;
		final short[] quantized2 = quant2Buf5;

		int temp = AMRNBOperations.shiftLeft16(indices[indicesOff], 2);
		residual1[0] = AMRNBPrecalcLSFTables.codebook1Lsf5[temp];
		residual1[1] = AMRNBPrecalcLSFTables.codebook1Lsf5[temp + 1];
		residual2[0] = AMRNBPrecalcLSFTables.codebook1Lsf5[temp + 2];
		residual2[1] = AMRNBPrecalcLSFTables.codebook1Lsf5[temp + 3];

		temp = AMRNBOperations.shiftLeft16(indices[indicesOff + 1], 2);
		residual1[2] = AMRNBPrecalcLSFTables.codebook2Lsf5[temp];
		residual1[3] = AMRNBPrecalcLSFTables.codebook2Lsf5[temp + 1];
		residual2[2] = AMRNBPrecalcLSFTables.codebook2Lsf5[temp + 2];
		residual2[3] = AMRNBPrecalcLSFTables.codebook2Lsf5[temp + 3];

		int signBit = indices[indicesOff + 2] & 1;
		temp = AMRNBOperations.shiftLeft16(indices[indicesOff + 2] >> 1, 2);
		if (signBit == 0)
		{
			residual1[4] = AMRNBPrecalcLSFTables.codebook3Lsf5[temp];
			residual1[5] = AMRNBPrecalcLSFTables.codebook3Lsf5[temp + 1];
			residual2[4] = AMRNBPrecalcLSFTables.codebook3Lsf5[temp + 2];
			residual2[5] = AMRNBPrecalcLSFTables.codebook3Lsf5[temp + 3];
		}
		else
		{
			residual1[4] = (short) AMRNBOperations.negate16(AMRNBPrecalcLSFTables.codebook3Lsf5[temp]);
			residual1[5] = (short) AMRNBOperations.negate16(AMRNBPrecalcLSFTables.codebook3Lsf5[temp + 1]);
			residual2[4] = (short) AMRNBOperations.negate16(AMRNBPrecalcLSFTables.codebook3Lsf5[temp + 2]);
			residual2[5] = (short) AMRNBOperations.negate16(AMRNBPrecalcLSFTables.codebook3Lsf5[temp + 3]);
		}

		temp = AMRNBOperations.shiftLeft16(indices[indicesOff + 3], 2);
		residual1[6] = AMRNBPrecalcLSFTables.codebook4Lsf5[temp];
		residual1[7] = AMRNBPrecalcLSFTables.codebook4Lsf5[temp + 1];
		residual2[6] = AMRNBPrecalcLSFTables.codebook4Lsf5[temp + 2];
		residual2[7] = AMRNBPrecalcLSFTables.codebook4Lsf5[temp + 3];

		temp = AMRNBOperations.shiftLeft16(indices[indicesOff + 4], 2);
		residual1[8] = AMRNBPrecalcLSFTables.codebook5Lsf5[temp];
		residual1[9] = AMRNBPrecalcLSFTables.codebook5Lsf5[temp + 1];
		residual2[8] = AMRNBPrecalcLSFTables.codebook5Lsf5[temp + 2];
		residual2[9] = AMRNBPrecalcLSFTables.codebook5Lsf5[temp + 3];

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			temp = AMRNBOperations.mult16(state.pastResidual[i], AMRNBConstants.LSP_PRED_FAC_AMR122);
			temp = AMRNBOperations.add16(AMRNBPrecalcRateLSFTables.lsfMeanAMR122[i], temp);
			quantized1[i] = (short) AMRNBOperations.add16(residual1[i], temp);
			quantized2[i] = (short) AMRNBOperations.add16(residual2[i], temp);
			state.pastResidual[i] = residual2[i];
		}

		LSPFuncs.enforceLsfSpacing(quantized1, 0, AMRNBConstants.LSF_SPACE, AMRNBConstants.LP_ORDER);
		LSPFuncs.enforceLsfSpacing(quantized2, 0, AMRNBConstants.LSF_SPACE, AMRNBConstants.LP_ORDER);
		System.arraycopy(quantized2, 0, state.pastLsf, 0, AMRNBConstants.LP_ORDER);
		LSPFuncs.lsfToLsp(quantized1, 0, lsp1_q, lsp1_qOff, AMRNBConstants.LP_ORDER);
		LSPFuncs.lsfToLsp(quantized2, 0, lsp2_q, lsp2_qOff, AMRNBConstants.LP_ORDER);
	}

	public static void interpolateLsf(short[] lsfOld, int lsfOldOff, short[] lsfNew, int lsfNewOff,
		int subframeOff, short[] lsfOut, int lsfOutOff)
	{
		if (subframeOff == 0)
		{
			for (int i = AMRNBConstants.LP_ORDER - 1; i >= 0; i--) 
			{
				int oldPart = lsfOld[lsfOldOff + i] >> 2;
				int newPart = lsfNew[lsfNewOff + i] >> 2;
				lsfOut[lsfOutOff + i] = (short) AMRNBOperations.add16(
					(short) (lsfOld[lsfOldOff + i] - oldPart), (short) newPart);
			}
		}
		else if (subframeOff == 40) 
		{
			for (int i = AMRNBConstants.LP_ORDER - 1; i >= 0; i--)
			{
				lsfOut[lsfOutOff + i] = (short) ((lsfOld[lsfOldOff + i] >> 1) + (lsfNew[lsfNewOff + i] >> 1));
			}
		} 
		else if (subframeOff == 80)
		{
			for (int i = AMRNBConstants.LP_ORDER - 1; i >= 0; i--)
			{
				int oldPart = lsfOld[lsfOldOff + i] >> 2;
				int newPart = lsfNew[lsfNewOff + i] >> 2;
				lsfOut[lsfOutOff + i] = (short) AMRNBOperations.add16(
					(short) oldPart, (short) (lsfNew[lsfNewOff + i] - newPart));
			}
		}
		else if (subframeOff == 120)
		{
			System.arraycopy(lsfNew, lsfNewOff, lsfOut, lsfOutOff, AMRNBConstants.LP_ORDER);
		}
	}
}

// Pulse Codebook Decoding, ported from opencore-amr.
final class PulseDecoding
{
	public static final short POS_CODE = 8191;
	public static final short NEG_CODE = -8191;

	private static final short[] signScratch = new short[AMRNBConstants.TRACKNUM_AMR102];
	private static final short[] posScratch = new short[8];

	public static void decode2Pulses9Bit(int subframeNr, int signBits, int positionBits,
		short[] innovation, int innovOff)
	{
		int j = (short) (positionBits & 64) >> 3;
		int k = (short) (AMRNBOperations.shiftLeft16(subframeNr, 1) + j);
		int pos0 = (positionBits & 7) * 5 + AMRNBPrecalcTables.startPos2p9b[k++];
		int pos1 = ((positionBits >> 3) & 7) * 5 + AMRNBPrecalcTables.startPos2p9b[k];

		Arrays.fill(innovation, innovOff, innovOff + AMRNBConstants.SUBF_SIZE, (short) 0);
		innovation[innovOff + pos0] = (short) ((signBits & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos1] = (short) (((signBits >> 1) & 1) != 0 ? 8191 : -8192);
	}

	public static void decode2Pulses11Bit(int signBits, int positionBits,
		short[] innovation, int innovOff)
	{
		int j = positionBits & 0x1;
		positionBits >>= 1;
		int pos0 = (positionBits & 0x7) * 5 + j * 2 + 1;

		positionBits >>= 3;
		j = positionBits & 0x3;
		positionBits >>= 2;
		int i = positionBits & 0x7;
		int pos1 = (j == 3) ? (i * 5 + 4) : (i * 5 + j);

		Arrays.fill(innovation, innovOff, innovOff + AMRNBConstants.SUBF_SIZE, (short) 0);
		innovation[innovOff + pos0] = (short) ((signBits & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos1] = (short) (((signBits >> 1) & 1) != 0 ? 8191 : -8192);
	}

	public static void decode3Pulses14Bit(int signBits, int positionBits,
		short[] innovation, int innovOff)
	{
		int pos0 = (positionBits & 0x7) * 5;
		positionBits >>= 3;
		int j = positionBits & 0x1;
		positionBits >>= 1;
		int pos1 = (positionBits & 0x7) * 5 + j * 2 + 1;
		positionBits >>= 3;
		j = positionBits & 0x1;
		positionBits >>= 1;
		int pos2 = (positionBits & 0x7) * 5 + j * 2 + 2;

		Arrays.fill(innovation, innovOff, innovOff + AMRNBConstants.SUBF_SIZE, (short) 0);
		innovation[innovOff + pos0] = (short) ((signBits & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos1] = (short) (((signBits >> 1) & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos2] = (short) (((signBits >> 2) & 1) != 0 ? 8191 : -8192);
	}

	public static void decode4Pulses17Bit(int signBits, int positionBits,
		short[] innovation, int innovOff)
	{
		int pos0 = AMRNBPrecalcTables.grayToBinary[positionBits & 0x7] * 5;
		positionBits >>= 3;
		int pos1 = AMRNBPrecalcTables.grayToBinary[positionBits & 0x7] * 5 + 1;
		positionBits >>= 3;
		int pos2 = AMRNBPrecalcTables.grayToBinary[positionBits & 0x7] * 5 + 2;
		positionBits >>= 3;
		int j = positionBits & 0x1;
		positionBits >>= 1;
		int pos3 = AMRNBPrecalcTables.grayToBinary[positionBits & 0x7] * 5 + 3 + j;

		Arrays.fill(innovation, innovOff, innovOff + AMRNBConstants.SUBF_SIZE, (short) 0);
		innovation[innovOff + pos0] = (short) ((signBits & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos1] = (short) (((signBits >> 1) & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos2] = (short) (((signBits >> 2) & 1) != 0 ? 8191 : -8192);
		innovation[innovOff + pos3] = (short) (((signBits >> 3) & 1) != 0 ? 8191 : -8192);
	}

	private static void expandSlots(int msb, int lsb, int slot1,
		int slot2, int slot3, short[] positions)
	{
		if (msb > 124) { msb = 124; }
		
		int ia = AMRNBOperations.mult16(msb, 1311);
		int tempWord32 = AMRNBOperations.mult32(ia, 25);
		ia = (short) (msb - (tempWord32 >> 1));
		int ib = AMRNBOperations.mult16(ia, 6554);
		tempWord32 = AMRNBOperations.mult32(ib, 5);
		ib = (short) (ia - (short) (tempWord32 >> 1));
		ib = AMRNBOperations.shiftLeft16(ib, 1);

		int ic = (short) (lsb - ((lsb >> 2) << 2));
		positions[slot1] = (short) (ib + (ic & 1));

		ib = AMRNBOperations.mult16(ia, 6554);
		ib = AMRNBOperations.shiftLeft16(ib, 1);
		positions[slot2] = (short) (ib + (ic >> 1));

		ib = lsb >> 2;
		ic = AMRNBOperations.mult16(msb, 1311);
		ic = AMRNBOperations.shiftLeft16(ic, 1);
		positions[slot3] = (short) AMRNBOperations.add16(ib, ic);
	}

	private static void expanPulseDecodingIndices(short[] indices,
		int indicesOff, short[] signsOut, short[] positionsOut)
	{
		System.arraycopy(indices, indicesOff, signsOut, 0, AMRNBConstants.TRACKNUM_AMR102);

		int msb = indices[indicesOff + AMRNBConstants.TRACKNUM_AMR102] >> 3;
		int lsb = indices[indicesOff + AMRNBConstants.TRACKNUM_AMR102] & 0x7;
		expandSlots(msb, lsb, 0, 4, 1, positionsOut);

		msb = indices[indicesOff + AMRNBConstants.TRACKNUM_AMR102 + 1] >> 3;
		lsb = indices[indicesOff + AMRNBConstants.TRACKNUM_AMR102 + 1] & 0x7;
		expandSlots(msb, lsb, 2, 6, 5, positionsOut);

		msb = indices[indicesOff + AMRNBConstants.TRACKNUM_AMR102 + 2] >> 2;
		lsb = indices[indicesOff + AMRNBConstants.TRACKNUM_AMR102 + 2] & 0x3;
		int tempWord32 = AMRNBOperations.mult32(msb, 25);
		int ia = (short) AMRNBOperations.shiftRight32(tempWord32, 1);
		int msbBase = (short) (ia + 12) >> 5;

		ia = AMRNBOperations.mult16(msbBase, 6554) & 1;
		int ib = AMRNBOperations.mult16(msbBase, 6554);
		tempWord32 = AMRNBOperations.mult32(ib, 5);
		ib = (short) (msbBase - (short) (tempWord32 >> 1));
		if (ia == 1) { ib = (short) (4 - ib); }
		
		ib = AMRNBOperations.shiftLeft16(ib, 1);
		positionsOut[3] = (short) AMRNBOperations.add16(ib, lsb & 0x1);

		ia = AMRNBOperations.mult16(msbBase, 6554);
		ia = AMRNBOperations.shiftLeft16(ia, 1);
		positionsOut[7] = (short) (ia + (lsb >> 1));
	}

	public static void decode8Pulses31Bit(short[] indices, int indicesOff,
		short[] innovation, int innovOff)
	{
		final short[] signs = signScratch;
		final short[] positions = posScratch;

		Arrays.fill(innovation, innovOff, innovOff + AMRNBConstants.CODE_SIZE, (short) 0);
		expanPulseDecodingIndices(indices, indicesOff, signs, positions);

		for (int j = 0; j < AMRNBConstants.TRACKNUM_AMR102; j++)
		{
			int pos1 = (short) ((positions[j] << 2) + j);
			int sign = (signs[j] == 0) ? POS_CODE : NEG_CODE;
			
			if (pos1 < AMRNBConstants.SUBF_SIZE) { innovation[innovOff + pos1] = (short) sign; }

			int pos2 = (short) ((positions[j + 4] << 2) + j);
			if (pos2 < pos1) { sign = AMRNBOperations.negate16(sign); }
			if (pos2 < AMRNBConstants.SUBF_SIZE)
			{
				innovation[innovOff + pos2] = (short) (innovation[innovOff + pos2] + sign);
			}
		}
	}

	public static void decode10Pulses35Bit(short[] indices, int indicesOff,
		short[] innovation, int innovOff)
	{
		Arrays.fill(innovation, innovOff, innovOff + AMRNBConstants.CODE_SIZE, (short) 0);

		for (int j = 0; j < AMRNBConstants.TRACKNUM; j++)
		{
			int tmp = indices[indicesOff + j];
			int pos1 = (short) ((short) (AMRNBPrecalcTables.grayToBinary[tmp & 7] * 5) + j);
			int sign = ((tmp >> 3) & 1) == 0 ? 4096 : -4096;
			innovation[innovOff + pos1] = (short) sign;

			int pos2 = (short) ((short) (AMRNBPrecalcTables.grayToBinary[indices[indicesOff + j + 5] & 7] * 5) + j);
			if (pos2 < pos1) { sign = AMRNBOperations.negate16(sign); }
			
			innovation[innovOff + pos2] = (short) (innovation[innovOff + pos2] + sign);
		}
	}
}

/**
 * Gain and pitch-lag decoding, ported from opencore-amr 0.1.6.
 */
final class PitchGainDecoder
{
	private static final short[] dgExp = new short[1];
	private static final short[] dgFrac = new short[1];
	
	public static int lookupPitchGain(int mode, int index)
	{
		int gain = AMRNBPrecalcGainTables.quantizationPitch[index];
		return (mode == AMRNBConstants.AMR122) ? (short) (gain & 0xfffc) : gain;
	}

	public static void decodeCodeGain(CBGainPrediction.State gainPred, int mode, int index,
		short[] innovation, int innovOff, short[] codeGain)
	{
		CBGainPrediction.predictCodeGain(gainPred, mode, innovation, innovOff, dgExp, dgFrac, null, null);
		final int exp = dgExp[0];
		final int frac = dgFrac[0];

		index &= 31;
		int tableIdx = index + (index << 1);

		if (mode == AMRNBConstants.AMR122)
		{
			int baseGain = (short) AMRNBOperations.pow2(exp, frac);
			baseGain = AMRNBOperations.shiftLeft16(baseGain, 4);
			codeGain[0] = (short) AMRNBOperations.shiftLeft16(
				AMRNBOperations.mult16(baseGain, AMRNBPrecalcGainTables.quantizationCode[tableIdx++]), 1);
		}
		else
		{
			int baseGain = (short) AMRNBOperations.pow2(14, frac);
			int L_tmp = AMRNBOperations.mult32(AMRNBPrecalcGainTables.quantizationCode[tableIdx++], baseGain);
			L_tmp = AMRNBOperations.shiftRight32(L_tmp, AMRNBOperations.sub16(9, exp));
			codeGain[0] = (short) (L_tmp >> 16);
		}

		int quantEnergy122 = AMRNBPrecalcGainTables.quantizationCode[tableIdx++];
		int quantEnergy = AMRNBPrecalcGainTables.quantizationCode[tableIdx];
		CBGainPrediction.updateGainPredictor(gainPred, quantEnergy122, quantEnergy);
	}

	public static void decodeGains(CBGainPrediction.State gainPred, int mode, int index, short[] innovation, int innovOff,
		boolean evenSubframe, short[] pitchGain, short[] codeGain)
	{
		index = AMRNBOperations.shiftLeft16(index, 2);
		int quantGain, quantEnergy, quantEnergy122;

		if (mode == AMRNBConstants.AMR102 || mode == AMRNBConstants.AMR74 || mode == AMRNBConstants.AMR67)
		{
			short[] table = AMRNBPrecalcGainTables.gainHighRates;
			pitchGain[0] = table[index];
			quantGain = table[index + 1];
			quantEnergy122 = table[index + 2];
			quantEnergy = table[index + 3];
		}
		else if (mode == AMRNBConstants.AMR475)
		{
			index = Math.min(index + (evenSubframe ? 0 : 2), 256 * 4 - 2);
			short[] table = AMRNBPrecalcGainTables.gainAMR475;
			pitchGain[0] = table[index];
			quantGain = table[index + 1];

			AMRNBOperations.log2(quantGain, dgExp, dgFrac);
			final int exp475 = (short) (dgExp[0] - 12);
			int roundedFrac = AMRNBOperations.shiftRightRound16(dgFrac[0], 5);
			int expTerm = AMRNBOperations.shiftLeft16(exp475, 10);
			quantEnergy122 = AMRNBOperations.add16(roundedFrac, expTerm);

			int L_product = (exp475 != 0x40000000 / 24660) ? (exp475 * 24660) << 1 : AMRNBOperations.MAX_32;
			int result = (dgFrac[0] * 24660) >> 15;
			int L_sum = L_product + (result << 1);
			if ((L_product ^ result) > 0 && ((L_sum ^ L_product) >> 31) != 0)
			{
				L_sum = (L_product >> 31) != 0 ? AMRNBOperations.MIN_32 : AMRNBOperations.MAX_32;
			}
			int L_tmp = AMRNBOperations.shiftLeft32(L_sum, 13);
			quantEnergy = AMRNBOperations.round16(L_tmp);
		}
		else
		{
			short[] table = AMRNBPrecalcGainTables.gainLowRates;
			pitchGain[0] = table[index];
			quantGain = table[index + 1];
			quantEnergy122 = table[index + 2];
			quantEnergy = table[index + 3];
		}

		CBGainPrediction.predictCodeGain(gainPred, mode, innovation, innovOff, dgExp, dgFrac, null, null);
		final int baseGain = (short) AMRNBOperations.pow2(14, dgFrac[0]);
		int L_tmp = AMRNBOperations.mult32(quantGain, baseGain);
		L_tmp = AMRNBOperations.shiftRight32(L_tmp, (short) (10 - dgExp[0]));
		codeGain[0] = (short) (L_tmp >> 16);

		CBGainPrediction.updateGainPredictor(gainPred, quantEnergy122, quantEnergy);
	}

	public static void decodePitchLag3(int index, int lagMin, int lagMax, int firstOrThird, int prevPitchLag,
		short[] pitchLag, short[] pitchLagFrac, boolean fourBitLag)
	{
		if (firstOrThird == 0)
		{
			if (index < 197)
			{
				int lagTemp = AMRNBOperations.mult16((short) (index + 2), 10923);
				int i = (short) (lagTemp + 19);
				pitchLag[0] = (short) i;
				i = (short) ((short) (i << 1) + pitchLag[0]);
				pitchLagFrac[0] = (short) ((short) (index - i) + 58);
			}
			else
			{
				pitchLag[0] = (short) (index - 112);
				pitchLagFrac[0] = 0;
			}
		}
		else if (!fourBitLag)
		{
			int i = (short) (((short) (index + 2) * 10923 >> 15) - 1);
			pitchLag[0] = (short) (i + lagMin);
			i = (short) (i + (short) (i << 1));
			pitchLagFrac[0] = (short) ((short) (index - 2) - i);
		}
		else
		{
			int lagTemp = prevPitchLag;
			if (AMRNBOperations.sub16(lagTemp, lagMin) > 5) { lagTemp = (short) (lagMin + 5); }
			if ((short) (lagMax - lagTemp) > 4) { lagTemp = (short) (lagMax - 4); }

			if (index < 4) 
			{
				pitchLag[0] = (short) ((short) (lagTemp - 5) + index);
				pitchLagFrac[0] = 0;
			}
			else if (index < 12)
			{
				int i = (short) (((short) (index - 5) * 10923 >> 15) - 1);
				pitchLag[0] = (short) (i + lagTemp);
				i = (short) (i + (short) (i << 1));
				pitchLagFrac[0] = (short) ((short) (index - 9) - i);
			} 
			else
			{
				pitchLag[0] = (short) ((short) (index - 12) + lagTemp + 1);
				pitchLagFrac[0] = 0;
			}
		}
	}

	public static void decodePitchLag6(int index, int lagMin, int lagMax, int firstOrThird,
		short[] pitchLag, short[] pitchLagFrac)
	{
		if (firstOrThird == 0)
		{
			if (index < 463)
			{
				int i = (short) (((short) (index + 5) * 5462 >> 15) + 17);
				pitchLag[0] = (short) i;
				i = (short) ((short) (i << 1) + pitchLag[0]);
				pitchLagFrac[0] = (short) ((short) (index - (short) (i << 1)) + 105);
			}
			else
			{
				pitchLag[0] = (short) (index - 368);
				pitchLagFrac[0] = 0;
			}
		}
		else
		{
			int windowMin = Math.max((short) (pitchLag[0] - 5), lagMin);
			int windowMax = (short) (windowMin + 9);
			if (windowMax > lagMax) { windowMin = (short) (lagMax - 9); }

			int i = (short) (((short) (index + 5) * 5462 >> 15) - 1);
			pitchLag[0] = (short) (i + windowMin);
			i = (short) ((short) (i + (short) (i << 1)) << 1);
			pitchLagFrac[0] = (short) ((short) (index - 3) - i);
		}
	}
}

// Phase Dispersion from innovation decoding and excitation, ported from opencore-amr.
final class PhaseDispersion
{
	public static final short DISPTHRESHOLDLOWER = 9830;
	public static final short DISPTHRESHOLDUPPER = 14746;

	private static final short[] innovSave = new short[AMRNBConstants.SUBF_SIZE];
	private static final short[] pulsePosBuf = new short[AMRNBConstants.SUBF_SIZE];

	public static final class State
	{
		public final short[] pastLtpGains = new short[5];
		public int prevLevel;
		public int prevCodeGain;
		public int onset;

		public State()
		{
			Arrays.fill(pastLtpGains, (short) 0);
			this.prevLevel = 0;
			this.prevCodeGain = 0;
			this.onset = 0;
		}
	}

	public static void applyPhaseDispersion(State state, int mode, short[] exc,
		int excOff, int codeGain, int pitchGain,
		short[] innovation, int innovOff, int pitchFactor, int excShift)
	{
		System.arraycopy(state.pastLtpGains, 0, state.pastLtpGains, 1, 4);
		state.pastLtpGains[0] = (short) pitchGain;

		int dispersionLevel;
		if (pitchGain < DISPTHRESHOLDUPPER) { dispersionLevel = (pitchGain > DISPTHRESHOLDLOWER) ? 1 : 0; }
		else { dispersionLevel = 2; }

		int tmp = (state.prevCodeGain * 16384) << 1;
		if (tmp > 0x1fffffff) { tmp = AMRNBOperations.MAX_32; }
		else if (tmp < -536870912) { tmp = AMRNBOperations.MIN_32; }
		else { tmp <<= 2; }
		
		int tmp1 = AMRNBOperations.round16(tmp);
		if (codeGain > tmp1) { state.onset = 2; }
		else if (state.onset > 0) { state.onset -= 1; }

		if (state.onset == 0)
		{
			int lowGainCount = 0;
			for (int i = 0; i < 5; i++)
			{
				if (state.pastLtpGains[i] < DISPTHRESHOLDLOWER) { lowGainCount++; }
			}
			if (lowGainCount > 2) { dispersionLevel = 0; }
		}

		if (dispersionLevel > state.prevLevel + 1 && state.onset == 0) { dispersionLevel -= 1; }
		if (dispersionLevel < 2 && state.onset > 0) { dispersionLevel += 1; }
		if (codeGain < 10) { dispersionLevel = 2; }

		state.prevLevel = dispersionLevel;
		state.prevCodeGain = codeGain;

		if (mode != AMRNBConstants.AMR122 && mode != AMRNBConstants.AMR102 && mode != AMRNBConstants.AMR74 && dispersionLevel < 2) {
			int pulseCount = 0;
			for (int i = 0; i < AMRNBConstants.SUBF_SIZE; i++)
			{
				if (innovation[innovOff + i] != 0) { pulsePosBuf[pulseCount++] = (short) i; }
				innovSave[i] = innovation[innovOff + i];
				innovation[innovOff + i] = 0;
			}

			short[] filterTable = (mode == AMRNBConstants.AMR795)
				? (dispersionLevel == 0 ? AMRNBPrecalcTables.phaseDispLowFilterAMR795 : AMRNBPrecalcTables.phaseDispMidFilterAMR795)
				: (dispersionLevel == 0 ? AMRNBPrecalcTables.phaseDispLowFilter : AMRNBPrecalcTables.phaseDispMidFilter);

			for (int pulseNr = 0; pulseNr < pulseCount; pulseNr++)
			{
				int pulsePos = pulsePosBuf[pulseNr];
				int savePulseDecoding = innovSave[pulsePos];
				int pImp = 0;
				for (int i = pulsePos; i < AMRNBConstants.SUBF_SIZE; i++)
				{
					tmp1 = (short) ((savePulseDecoding * filterTable[pImp++]) >> 15);
					innovation[innovOff + i] = (short) AMRNBOperations.add16(innovation[innovOff + i], tmp1);
				}
				for (int i = 0; i < pulsePos; i++)
				{
					tmp1 = (short) ((savePulseDecoding * filterTable[pImp++]) >> 15);
					innovation[innovOff + i] = (short) AMRNBOperations.add16(innovation[innovOff + i], tmp1);
				}
			}
		}

		for (int i = 0; i < AMRNBConstants.SUBF_SIZE; i++)
		{
			tmp = AMRNBOperations.mult32(exc[excOff + i], pitchFactor);
			int tmp2 = (innovation[innovOff + i] * codeGain) << 1;
			tmp = AMRNBOperations.add32(tmp, tmp2);
			tmp = AMRNBOperations.shiftLeft32(tmp, excShift);
			exc[excOff + i] = (short) AMRNBOperations.round16(tmp);
		}
	}
}

// Core AMR-NB Frame decoder. Receives the vector of quantized parameters and
// returns 160 PCM frames, which comprise an AMR frame.
final class AMRFrameDecoder
{
	private static final short EXC_BASE = AMRNBConstants.PITCH_LAG_MAX + AMRNBConstants.INTERP_FILTER_SIZE;

	private static final short[] INIT_LSP = { 30000, 26000, 21000, 15000, 8000, 0, -8000, -15000, -21000, -26000 };
	private static final short[] interpBuf = new short[AMRNBConstants.LP_ORDER];

	private static final short[] lspNewBuf = new short[AMRNBConstants.LP_ORDER];
	private static final short[] lspMidBuf = new short[AMRNBConstants.LP_ORDER];
	private static final short[] prevLsfBuf = new short[AMRNBConstants.LP_ORDER];
	private static final short[] lsfInterpBuf = new short[AMRNBConstants.LP_ORDER];
	private static final short[] innovationBuf = new short[AMRNBConstants.SUBF_SIZE];
	private static final short[] excSharpBuf = new short[AMRNBConstants.SUBF_SIZE];
	private static final short[] excEnhancedBuf = new short[AMRNBConstants.SUBF_SIZE];
	private static final short[] pitchLagBuf = new short[1];
	private static final short[] pitchLagFracBuf = new short[1];
	private static final short[] pitchGainBuf = new short[1];
	private static final short[] codeGainBuf = new short[1];
	private static final short[] azBuf = new short[(4 * AMRNBConstants.LP_ORDER) + 4];

	private static final class Frame
	{
		int paramIdx;
		int pitchLag;
		int pitchGain;
		int codeGain;
		int mixedGain;
		int sharpFactor;
		int gainIdx475;
	}

	private static final Frame frame = new Frame();

	public static final class State
	{
		public final short[] excHistory = new short[AMRNBConstants.SUBF_SIZE + EXC_BASE];
		public final short[] lspPrev = new short[AMRNBConstants.LP_ORDER];
		public final short[] synthMem = new short[AMRNBConstants.LP_ORDER];
		public int pitchSharp;
		public int prevPitchLag;
		public final GainAveraging.State cbGainAvgState = new GainAveraging.State();
		public final LSPAveraging.LspAvgState lspAvgState = new LSPAveraging.LspAvgState();
		public final LSFDequantization.State lsfState = new LSFDequantization.State();
		public final CBGainPrediction.State gainPredState = new CBGainPrediction.State();
		public final PhaseDispersion.State phaseDispState = new PhaseDispersion.State();

		public State()
		{
			Arrays.fill(this.excHistory, 0, EXC_BASE, (short) 0);
			Arrays.fill(this.synthMem, (short) 0);
			this.pitchSharp = AMRNBConstants.PITCH_SHARP_MIN;
			this.prevPitchLag = 40;
			System.arraycopy(INIT_LSP, 0, this.lspPrev, 0, AMRNBConstants.LP_ORDER);
		}

	}

	public static void synthesizeFrame(State state, int mode, short[] params,
		byte[] pcmOut, int pcmByteOff)
	{
		final Frame f = frame;
		f.gainIdx475 = 0;
		f.paramIdx = decodeLsfs(state, mode, params);

		int lpcIdx = 0;
		for (int subframeNr = 0, subframeOff = 0; subframeNr < 4; subframeNr++, subframeOff += AMRNBConstants.SUBF_SIZE)
		{
			boolean evenSubframe = (subframeNr & 1) == 0;
			int deltaLagFlag = subframeOff;
			if (subframeOff == (AMRNBConstants.FRAME_SIZE >> 1) && mode != AMRNBConstants.AMR475 && mode != AMRNBConstants.AMR515)
			{
				deltaLagFlag = 0;
			}

			decodePitchLag(state, mode, params, f, deltaLagFlag);
			decodeInnovation(state, mode, params, f, subframeNr);
			decodeGains(state, mode, params, f, evenSubframe);
			prepForExcitation(state, mode, f, subframeOff);
			buildExcitation(state, mode, f);
			synthesizeSubframe(state, f, lpcIdx, subframeOff, pcmOut, pcmByteOff);

			lpcIdx += AMRNBConstants.LP_ORDER1;
		}

		LSPAveraging.averageLsp(state.lspAvgState, state.lsfState.pastLsf, 0);
	}

	private static int decodeLsfs(State state, int mode, short[] params)
	{
		System.arraycopy(state.lsfState.pastLsf, 0, prevLsfBuf, 0, AMRNBConstants.LP_ORDER);

		int paramIdx;
		if (mode != AMRNBConstants.AMR122)
		{
			LSFDequantization.dequantizeLsf3(state.lsfState, mode, params, 0, lspNewBuf, 0);
			paramIdx = 3;
			interpolateLpc2Point(state.lspPrev, 0, lspNewBuf, 0, azBuf, 0);
		}
		else
		{
			LSFDequantization.dequantizeLsf5(state.lsfState, params, 0, lspMidBuf, 0, lspNewBuf, 0);
			paramIdx = 5;
			interpolateLpc3Point(state.lspPrev, 0, lspMidBuf, 0, lspNewBuf, 0, azBuf, 0);
		}

		System.arraycopy(lspNewBuf, 0, state.lspPrev, 0, AMRNBConstants.LP_ORDER);
		return paramIdx;
	}

	private static void decodePitchLag(State state, int mode, short[] params, Frame f, int deltaLagFlag)
	{
		final int idx = params[f.paramIdx++];
		int pitchLagFrac;

		if (mode != AMRNBConstants.AMR122)
		{
			boolean fourBitLag = (mode <= AMRNBConstants.AMR67);
			int lagDeltaLow = (mode == AMRNBConstants.AMR795) ? 10 : 5;
			int lagDeltaRange = (mode == AMRNBConstants.AMR795) ? 19 : 9;

			int lagMin = Math.max((short) (state.prevPitchLag - lagDeltaLow), AMRNBConstants.PITCH_LAG_MIN);
			int lagMax = (short) (lagMin + lagDeltaRange);
			if (lagMax > AMRNBConstants.PITCH_LAG_MAX)
			{
				lagMin = (short) (AMRNBConstants.PITCH_LAG_MAX - lagDeltaRange);
				lagMax = AMRNBConstants.PITCH_LAG_MAX;
			}

			PitchGainDecoder.decodePitchLag3(idx, lagMin, lagMax, deltaLagFlag, state.prevPitchLag,
				pitchLagBuf, pitchLagFracBuf, fourBitLag);
			f.pitchLag = pitchLagBuf[0];
			pitchLagFrac = pitchLagFracBuf[0];
			Filtering.predictAdaptiveCodebook(state.excHistory, EXC_BASE, f.pitchLag, pitchLagFrac,
				AMRNBConstants.SUBF_SIZE, true);
		}
		else
		{
			PitchGainDecoder.decodePitchLag6(idx, AMRNBConstants.PITCH_LAG_MIN_AMR122, AMRNBConstants.PITCH_LAG_MAX,
				deltaLagFlag, pitchLagBuf, pitchLagFracBuf);
			f.pitchLag = pitchLagBuf[0];
			pitchLagFrac = pitchLagFracBuf[0];
			if (deltaLagFlag != 0 && idx >= 61)
			{
				f.pitchLag = state.prevPitchLag;
				pitchLagFrac = 0;
			}
			Filtering.predictAdaptiveCodebook(state.excHistory, EXC_BASE, f.pitchLag, pitchLagFrac,
				AMRNBConstants.SUBF_SIZE, false);
		}
		pitchLagBuf[0] = (short) f.pitchLag;
	}

	private static void decodeInnovation(State state, int mode, short[] params, Frame f, int subframeNr)
	{
		final short[] innovation = innovationBuf;
		f.pitchGain = 0;

		int sharpSource = state.pitchSharp;
		if (mode == AMRNBConstants.AMR475 || mode == AMRNBConstants.AMR515)
		{
			int idx = params[f.paramIdx++];
			int signBits = params[f.paramIdx++];
			PulseDecoding.decode2Pulses9Bit(subframeNr, signBits, idx, innovation, 0);
		}
		else if (mode == AMRNBConstants.AMR59)
		{
			int idx = params[f.paramIdx++];
			int signBits = params[f.paramIdx++];
			PulseDecoding.decode2Pulses11Bit(signBits, idx, innovation, 0);
		}
		else if (mode == AMRNBConstants.AMR67)
		{
			int idx = params[f.paramIdx++];
			int signBits = params[f.paramIdx++];
			PulseDecoding.decode3Pulses14Bit(signBits, idx, innovation, 0);
		}
		else if (mode <= AMRNBConstants.AMR795)
		{
			int idx = params[f.paramIdx++];
			int signBits = params[f.paramIdx++];
			PulseDecoding.decode4Pulses17Bit(signBits, idx, innovation, 0);
		}
		else if (mode == AMRNBConstants.AMR102)
		{
			PulseDecoding.decode8Pulses31Bit(params, f.paramIdx, innovation, 0);
			f.paramIdx += 7;
		}
		else
		{
			int idx = params[f.paramIdx++];
			f.pitchGain = PitchGainDecoder.lookupPitchGain(mode, idx);
			PulseDecoding.decode10Pulses35Bit(params, f.paramIdx, innovation, 0);
			f.paramIdx += 10;
			sharpSource = f.pitchGain;
		}

		int tmp = sharpSource << 1;
		int sharpFactor = (tmp != (short) tmp)
			? (sharpSource > 0 ? AMRNBOperations.MAX_16 : AMRNBOperations.MIN_16)
			: tmp;

		for (int i = f.pitchLag; i < AMRNBConstants.SUBF_SIZE; i++)
		{
			int temp = AMRNBOperations.mult16(innovation[i - f.pitchLag], sharpFactor);
			innovation[i] = (short) AMRNBOperations.add16(innovation[i], temp);
		}
	}

	private static void decodeGains(State state, int mode, short[] params, Frame f, boolean evenSubframe)
	{
		final short[] innovation = innovationBuf;

		if (mode == AMRNBConstants.AMR475)
		{
			if (evenSubframe) { f.gainIdx475 = params[f.paramIdx++]; }
			PitchGainDecoder.decodeGains(state.gainPredState, mode, f.gainIdx475, innovation,
				0, evenSubframe, pitchGainBuf, codeGainBuf);
			f.pitchGain = pitchGainBuf[0];
			f.codeGain = codeGainBuf[0];
			f.sharpFactor = Math.min(f.pitchGain, AMRNBConstants.PITCH_SHARP_MAX);
		}
		else if (mode <= AMRNBConstants.AMR74 || mode == AMRNBConstants.AMR102)
		{
			int idx = params[f.paramIdx++];
			PitchGainDecoder.decodeGains(state.gainPredState, mode, idx, innovation, 0, evenSubframe,
				pitchGainBuf, codeGainBuf);
			f.pitchGain = pitchGainBuf[0];
			f.codeGain = codeGainBuf[0];
			f.sharpFactor = Math.min(f.pitchGain, AMRNBConstants.PITCH_SHARP_MAX);
			if (mode == AMRNBConstants.AMR102 && state.prevPitchLag > AMRNBConstants.SUBF_SIZE + 5)
			{
				f.sharpFactor >>= 2;
			}
		}
		else
		{
			int idx = params[f.paramIdx++];
			if (mode == AMRNBConstants.AMR795)
			{
				f.pitchGain = PitchGainDecoder.lookupPitchGain(mode, idx);
				idx = params[f.paramIdx++];
				PitchGainDecoder.decodeCodeGain(state.gainPredState, mode, idx, innovation, 0, codeGainBuf);
				f.codeGain = codeGainBuf[0];
				f.sharpFactor = Math.min(f.pitchGain, AMRNBConstants.PITCH_SHARP_MAX);
			}
			else
			{
				PitchGainDecoder.decodeCodeGain(state.gainPredState, mode, idx, innovation, 0, codeGainBuf);
				f.codeGain = codeGainBuf[0];
				f.sharpFactor = f.pitchGain;
			}
		}

		if (mode != AMRNBConstants.AMR475 || !evenSubframe)
		{
			state.pitchSharp = Math.min(f.pitchGain, AMRNBConstants.PITCH_SHARP_MAX);
		}
		f.sharpFactor = AMRNBOperations.shiftLeft16(f.sharpFactor, 1);
	}

	private static void prepForExcitation(State state, int mode, Frame f, int subframeOff)
	{
		if (f.sharpFactor > 16384)
		{
			for (int i = 0; i < AMRNBConstants.SUBF_SIZE; i++)
			{
				int temp = AMRNBOperations.mult16(state.excHistory[EXC_BASE + i], f.sharpFactor);
				int tmp = AMRNBOperations.mult32(temp, f.pitchGain);
				if (mode == AMRNBConstants.AMR122) {
					tmp >>= 1;
				}
				excSharpBuf[i] = (short) AMRNBOperations.round16(tmp);
			}
		}

		LSFDequantization.interpolateLsf(prevLsfBuf, 0, state.lsfState.pastLsf, 0, subframeOff, lsfInterpBuf, 0);
		f.mixedGain = GainAveraging.averageCodeGain(state.cbGainAvgState, mode, f.codeGain,
			lsfInterpBuf, 0, state.lspAvgState.lspMean, 0);
		if (mode > AMRNBConstants.AMR67 && mode != AMRNBConstants.AMR102) { f.mixedGain = f.codeGain; }
	}

	private static void buildExcitation(State state, int mode, Frame f)
	{
		final int pitchFactor = (mode <= AMRNBConstants.AMR102) ? f.pitchGain : (f.pitchGain >> 1);
		final int excShift = (mode <= AMRNBConstants.AMR102) ? 1 : 2;

		for (int i = 0; i < AMRNBConstants.SUBF_SIZE; i++)
		{
			short excSample = state.excHistory[EXC_BASE + i];
			excEnhancedBuf[i] = excSample;
			int tmp = AMRNBOperations.mult32(excSample, pitchFactor);
			tmp = AMRNBOperations.mulAcc32(tmp, innovationBuf[i], f.codeGain);
			tmp = AMRNBOperations.shiftLeft32(tmp, excShift);
			state.excHistory[EXC_BASE + i] = (short) AMRNBOperations.round16(tmp);
		}

		PhaseDispersion.applyPhaseDispersion(state.phaseDispState, mode, excEnhancedBuf, 0, f.mixedGain, f.pitchGain,
			innovationBuf, 0, pitchFactor, excShift);
	}

	private static void synthesizeSubframe(State state, Frame f, int lpcIdx, int subframeOff,
		byte[] pcmOut, int pcmByteOff)
	{
		final int outByteOff = pcmByteOff + 2 * subframeOff;

		if (f.sharpFactor > 16384)
		{
			for (int i = 0; i < AMRNBConstants.SUBF_SIZE; i++)
			{
				excSharpBuf[i] = (short) AMRNBOperations.add16(excSharpBuf[i], excEnhancedBuf[i]);
			}
			GainControl.agc2(excEnhancedBuf, 0, excSharpBuf, 0, AMRNBConstants.SUBF_SIZE);
			Filtering.synthesisFilter(azBuf, lpcIdx, excSharpBuf, pcmOut, outByteOff,
				AMRNBConstants.SUBF_SIZE, state.synthMem);
		}
		else
		{
			Filtering.synthesisFilter(azBuf, lpcIdx, excEnhancedBuf, pcmOut, outByteOff,
				AMRNBConstants.SUBF_SIZE, state.synthMem);
		}

		int tailByteOff = outByteOff + 2 * (AMRNBConstants.SUBF_SIZE - AMRNBConstants.LP_ORDER);
		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			state.synthMem[i] = AMRNBOperations.read16LE(pcmOut, tailByteOff + 2 * i);
		}

		System.arraycopy(state.excHistory, AMRNBConstants.SUBF_SIZE, state.excHistory, 0, EXC_BASE);
		state.prevPitchLag = f.pitchLag;
	}

	public static void interpolateLpc3Point(short[] lspPrev, int lspPrevOff, short[] lspMid, int lspMidOff,
		short[] lspNew, int lspNewOff, short[] lpcCoefs, int lpcOff)
	{
		final short[] interp = interpBuf;

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			interp[i] = (short) ((lspPrev[lspPrevOff + i] >> 1) + (lspMid[lspMidOff + i] >> 1));
		}
		LSPFuncs.lspToLpc(interp, 0, lpcCoefs, lpcOff);
		LSPFuncs.lspToLpc(lspMid, lspMidOff, lpcCoefs, lpcOff + AMRNBConstants.LP_ORDER1);

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			interp[i] = (short) ((lspMid[lspMidOff + i] >> 1) + (lspNew[lspNewOff + i] >> 1));
		}
		LSPFuncs.lspToLpc(interp, 0, lpcCoefs, lpcOff + 2 * AMRNBConstants.LP_ORDER1);
		LSPFuncs.lspToLpc(lspNew, lspNewOff, lpcCoefs, lpcOff + 3 * AMRNBConstants.LP_ORDER1);
	}

	public static void interpolateLpc2Point(short[] lspPrev, int lspPrevOff, short[] lspNew, int lspNewOff,
		short[] lpcCoefs, int lpcOff)
	{
		final short[] interp = interpBuf;

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			short temp = (short) (lspPrev[lspPrevOff + i] - (lspPrev[lspPrevOff + i] >> 2));
			interp[i] = (short) (temp + (lspNew[lspNewOff + i] >> 2));
		}
		LSPFuncs.lspToLpc(interp, 0, lpcCoefs, lpcOff);

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			interp[i] = (short) ((lspNew[lspNewOff + i] >> 1) + (lspPrev[lspPrevOff + i] >> 1));
		}
		LSPFuncs.lspToLpc(interp, 0, lpcCoefs, lpcOff + AMRNBConstants.LP_ORDER1);

		for (int i = 0; i < AMRNBConstants.LP_ORDER; i++)
		{
			short temp = (short) (lspNew[lspNewOff + i] - (lspNew[lspNewOff + i] >> 2));
			interp[i] = (short) (temp + (lspPrev[lspPrevOff + i] >> 2));
		}
		LSPFuncs.lspToLpc(interp, 0, lpcCoefs, lpcOff + 2 * AMRNBConstants.LP_ORDER1);
		LSPFuncs.lspToLpc(lspNew, lspNewOff, lpcCoefs, lpcOff + 3 * AMRNBConstants.LP_ORDER1);
	}
}
