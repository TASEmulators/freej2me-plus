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

import java.io.InputStream;
import java.io.IOException;

import java.util.Arrays;

import org.recompile.mobile.Mobile;

public final class WAVImaADPCMDecoder
{

	/* Information about this audio format: https://wiki.multimedia.cx/index.php/IMA_ADPCM */

	/* 
	 * Variables to hold the previously decoded sample and step used, per channel (if needed) 
	 * "NOTE: Arrays that won't be reassigned (but its values can still change) and variables 
	 * that won't be changed are marked as final throughout the code to identify that they
	 * are not meant to be changed at any point, and to also optimize the decoder's
	 * execution as much as possible since FreeJ2ME has a habit of freezing when adpcm samples 
	 * are being decoded. So far only seems to happen in Java 8 and on my more limited devices."
	 *     - @AShiningRay
	 */
	private static final byte LEFTCHANNEL = 0;
	private static final byte RIGHTCHANNEL = 1;

	private static final byte IMAHEADERSIZE = 60;
	
	private static final byte[] ima_step_index_table = 
	{
		-1, -1, -1, -1, 2, 4, 6, 8, 
		-1, -1, -1, -1, 2, 4, 6, 8
	};
	
	private static final short[] ima_step_size_table = 
	{
		7, 8, 9, 10, 11, 12, 13, 14, 16, 17,
		19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
		50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
		130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
		337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
		876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
		2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358,
		5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
		15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
	};

	private static final short[] predictedSample = {0, 0};
	private static final byte[] tableIndex = {0, 0};

	/* 
	 * This method will decode IMA WAV ADPCM into linear PCM_S16LE.
	 */
	public static final byte[] decodeADPCM(final byte[] input, int inputSize, final short numChannels, int frameSize)
	{
		inputSize = Math.max(0, Math.min(input.length, inputSize));
		frameSize = (frameSize > 0) ? frameSize : inputSize;

		int inputIndex = 0, outputIndex = WAVTools.PCMHEADERSIZE;

		/* 
		 * Make sure that the output size is 4 times as big as input's due to IMA ADPCM being able to pack 4 bytes of standard PCM 
		 * data into a single one, with 44 additional bytes in place to accomodate for the new header that will be created afterwards.
		 */
		final byte[] output = new byte[WAVTools.PCMHEADERSIZE + (inputSize << 2)];

		/* Initialize the predictor's sample and step values. */
		predictedSample[LEFTCHANNEL] = 0;
		tableIndex[LEFTCHANNEL] = 0;
		predictedSample[RIGHTCHANNEL] = 0;
		tableIndex[RIGHTCHANNEL] = 0;

		/* 
		 * In the very rare cases where some j2me app might use stereo IMA ADPCM, 
		 * we should decode each audio channel. 
		 * 
		 * If the format is stereo, it is assumed to be interleaved, which means that
		 * the stream will have a left channel sample followed by a right channel sample,
		 * followed by a left... and so on. In ADPCM those samples are setup so that 4 bytes
		 * from the left channel are followed by 4 bytes of the right channel.
		 * 
		 * https://wiki.multimedia.cx/index.php/Microsoft_IMA_ADPCM.
		 */
		if (numChannels == 2)
		{
			while (inputIndex + 8 <= inputSize)
			{
				final int blockEnd = Math.min(inputIndex + frameSize, inputSize);

				/* 
				 * For each 4 bits used in IMA ADPCM, 16 must be used for PCM so adjust 
				 * indices and sizes accordingly. Byte 3 is reserved and has no practical 
				 * use for us.
				 */

				/* Bytes 0 and 1 describe the chunk's initial predictor value (little-endian), clamp it even in case of issues such as to try and preserve the decoded stream's quality. */
				predictedSample[LEFTCHANNEL] = (short) ((input[inputIndex] & 0xFF) | ((input[inputIndex + 1] & 0xFF) << 8));
				/* Byte 2 is the chunk's initial index on the step_size_table. Clamp as well */
				tableIndex[LEFTCHANNEL] = (byte) Math.max(0, Math.min(input[inputIndex + 2] & 0xFF, 88));
				inputIndex += 4;

				/* Similar to above, but bytes 4 and 5 */
				predictedSample[RIGHTCHANNEL] = (short) ((input[inputIndex] & 0xFF) | ((input[inputIndex + 1] & 0xFF) << 8));
				/* Byte 6 */
				tableIndex[RIGHTCHANNEL] = (byte) Math.max(0, Math.min(input[inputIndex + 2] & 0xFF, 88));
				inputIndex += 4;

				/* 
				 * So in the case it's a stereo stream, decode 4 nibbles from both left and right channels, interleaving
				 * them in the resulting PCM stream.
				 */
				
				while (inputIndex + 8 <= blockEnd && outputIndex + 32 <= output.length)
				{
					// Left channel
					for (int b = 0; b < 4; b++)
					{
						final int nibbles = input[inputIndex + b] & 0xFF;
						final int baseOutput = outputIndex + (b << 3);

						final short s0 = decodeSample(LEFTCHANNEL, (byte) (nibbles & 0x0F));
						output[baseOutput] = (byte) (s0 & 0xFF);
						output[baseOutput + 1] = (byte) ((s0 >> 8) & 0xFF);

						final short s1 = decodeSample(LEFTCHANNEL, (byte) ((nibbles >> 4) & 0x0F));
						output[baseOutput + 4] = (byte) (s1 & 0xFF);
						output[baseOutput + 5] = (byte) ((s1 >> 8) & 0xFF);
					}

					// Right channel
					for (int b = 0; b < 4; b++)
					{
						final int nibbles = input[inputIndex + 4 + b] & 0xFF;
						final int baseOutput = outputIndex + (b << 3) + 2;

						final short s0 = decodeSample(RIGHTCHANNEL, (byte) (nibbles & 0x0F));
						output[baseOutput] = (byte) (s0 & 0xFF);
						output[baseOutput + 1] = (byte) ((s0 >> 8) & 0xFF);

						final short s1 = decodeSample(RIGHTCHANNEL, (byte) ((nibbles >> 4) & 0x0F));
						output[baseOutput + 4] = (byte) (s1 & 0xFF);
						output[baseOutput + 5] = (byte) ((s1 >> 8) & 0xFF);
					}

					inputIndex += 8;
					outputIndex += 32;
				}

				// Advance to the end of the current block in case trailing pad bytes exist
				inputIndex = blockEnd;
			}
		}
		else
		{
			/* 
			 * If it's mono, just decode nibbles from ADPCM into PCM data sequentially, there's no sample 
			 * interleaving to worry about, much less multiple channels, so we only use channel 0.
			 */
			while (inputIndex + 4 <= inputSize)
			{
				final int blockEnd = Math.min(inputIndex + frameSize, inputSize);

				predictedSample[LEFTCHANNEL] = (short) ((input[inputIndex] & 0xFF) | ((input[inputIndex + 1] & 0xFF) << 8));
				tableIndex[LEFTCHANNEL] = (byte) Math.max(0, Math.min(input[inputIndex + 2] & 0xFF, 88));
				inputIndex += 4;

				while (inputIndex < blockEnd && outputIndex + 4 <= output.length)
				{
					final int nibbles = input[inputIndex++] & 0xFF;

					final short s0 = decodeSample(LEFTCHANNEL, (byte) (nibbles & 0x0F));
					output[outputIndex] = (byte) (s0 & 0xFF);
					output[outputIndex + 1] = (byte) ((s0 >> 8) & 0xFF);
					outputIndex += 2;

					final short s1 = decodeSample(LEFTCHANNEL, (byte) ((nibbles >> 4) & 0x0F));
					output[outputIndex] = (byte) (s1 & 0xFF);
					output[outputIndex + 1] = (byte) ((s1 >> 8) & 0xFF);
					outputIndex += 2;
				}

				inputIndex = blockEnd;
			}
		}

		return output;
	}

	/* This method will decode a single IMA ADPCM sample to linear PCM_S16LE sample. */
	private static final short decodeSample(final byte channel, final byte adpcmSample)
	{
		/* 
		 * This decode procedure is mostly based on the following document:
		 * https://www.cs.columbia.edu/~hgs/audio/dvi/IMA_ADPCM.pdf
		 */

		/* 
		 * Get the step size from the last table index saved for this channel, to be used when decoding 
		 * the new given sample. 
		 */
		final int stepSize = ima_step_size_table[tableIndex[channel]];
		
		/* 
		 * This follows the first optimization of the original IMA ADPCM diff calculation formula
		 * found in https://wiki.multimedia.cx/index.php/IMA_ADPCM ()
		 */
    	int diff = ((stepSize * (adpcmSample & 0x07)) + (stepSize >> 1)) >> 2;

		// Negate if the sign bit is set 
		if ((adpcmSample & 8) != 0) { diff = -diff; }

		/* 
		 * Clamps the value of the decoded sample to that of a short. At this point, it
		 * should already fit nicely into a short type value range as per columbia's doc.
		 */
		predictedSample[channel] = (short) Math.max(Short.MIN_VALUE, Math.min(predictedSample[channel] + diff, Short.MAX_VALUE));

		/* Basically columbia doc's "calculate stepsize" snippet */
		tableIndex[channel] += ima_step_index_table[adpcmSample];
		tableIndex[channel] = (byte) Math.max(0, Math.min(tableIndex[channel], 88));

		return predictedSample[channel];
	}

	/* Decode the received IMA WAV ADPCM stream into a signed PCM16LE byte array, then return it to PlatformPlayer. */
	public static final byte[] decodeImaAdpcm(final InputStream stream, final int[] wavHeaderData) throws IOException
	{
		// wavHeaderData[5] contains the correct data length specified by the IMA header that may not match the file's size due to padding and alignment, which is why we use it instead of stream.available().
		final byte[] input = new byte[wavHeaderData[5]];
		WAVTools.readInputStreamData(stream, input, 0, wavHeaderData[5]);

		byte[] decodedData = decodeADPCM(input, wavHeaderData[5], (short) wavHeaderData[2], wavHeaderData[3]);

		return WAVTools.upsample(decodedData, wavHeaderData[1], WAVTools.hostSampleRate, (short) wavHeaderData[2], (short) 16, decodedData.length);
	}
}
