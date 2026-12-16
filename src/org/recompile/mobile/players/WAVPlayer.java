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
package org.recompile.mobile.players;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineListener;

import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;

/* IMA ADPCM WAV support */
import javax.microedition.media.decoders.WAVTools;
import javax.microedition.media.decoders.WAVImaADPCMDecoder;
import javax.microedition.media.decoders.WAVYamahaADPCMDecoder;
import javax.microedition.media.decoders.WAVG726Decoder;
/* WAV a/u-law support */
import javax.microedition.media.decoders.WAVLawDecoder;

import org.recompile.mobile.Mobile;

public class WAVPlayer extends BasicPlayer implements LineListener
{
	/* PCM WAV variables */
	private byte[] tmpStream;
	public Clip wavClip;
	private int[] wavHeaderData = new int[7];
	private volatile int numLoops = 0;
	private volatile boolean isExplicitStop = false;
	private volatile AudioInputStream audioStream;

	public WAVPlayer(InputStream stream)
	{
		/*
		 * A wav header is generally 44-bytes long (up to 60 for IMA ADPCM), and it is what we need to read in order
		 * to get the stream's format, frame size, bit rate, number of channels, etc. which gives us information
		 * on the kind of codec needed to play or decode the incoming stream. The stream needs to be reset
		 * or else PCM files will be loaded without a header and it might cause issues with playback.
		 */
		try
		{
			stream.mark(stream.available());
			wavHeaderData = WAVTools.readHeader(stream);
			stream.reset();
			stream.skip(wavHeaderData[6]);

			tmpStream = new byte[stream.available()];
			stream.read(tmpStream, 0, stream.available());

			/* Process the wave data */
			if(wavHeaderData[0] == 1) // standard PCM WAV, just upsample it
			{
				audioStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVTools.upsample(tmpStream, wavHeaderData[1], WAVTools.hostSampleRate, (short) wavHeaderData[2], (short) wavHeaderData[4], wavHeaderData[5])));
			}
			else if(wavHeaderData[0] == 3) // IEEE Float
			{
				audioStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVTools.convertFloatToS16(tmpStream, wavHeaderData[2], wavHeaderData[1], wavHeaderData[5])));
			}
			else if(wavHeaderData[0] == 6) // A-Law GSM WAV
			{
				audioStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVLawDecoder.decodeALaw(tmpStream, wavHeaderData)));
			}
			else if(wavHeaderData[0] == 7) // u-Law GSM WAV
			{
				audioStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVLawDecoder.decodeULaw(tmpStream, wavHeaderData)));
			}
			else if(wavHeaderData[0] == 17) // IMA ADPCM
			{
				audioStream =AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVImaADPCMDecoder.decodeImaAdpcm(new ByteArrayInputStream(tmpStream), wavHeaderData)));
			}
			else if(wavHeaderData[0] == 32) // Yamaha ADPCM-B / SMAF ADPCM
			{
				audioStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVYamahaADPCMDecoder.ADPCMBDecode(tmpStream, wavHeaderData[1], wavHeaderData[2])));
			}
			else if(wavHeaderData[0] == 64) // G.721 32Kbps ADPCM
			{
				audioStream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(WAVG726Decoder.decodeADPCM(tmpStream, wavHeaderData[1], wavHeaderData[2], WAVG726Decoder.RATE_32KBPS)));
			}
			else /* Unknown format. */
			{
				Mobile.log(Mobile.LOG_WARNING, WAVPlayer.class.getName() + ": " + "WAV Format is " + wavHeaderData[0] + " (Unsupported).");
			}

			wavClip = AudioSystem.getClip();
			/* Like for midi, we need to listen for END_OF_MEDIA events here too. */
			wavClip.addLineListener(this);

			wavClip.open(audioStream);
		} catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, WAVPlayer.class.getName() + ": " + "Could not prepare wav stream:" + e.getMessage()); }
	}

	public void realize() { platform.state = Player.REALIZED; }

	public void prefetch() { platform.state = Player.PREFETCHED; }

	public void start()
	{
		if (Mobile.isPaused && (platform.state != Player.STARTED || wavClip == null || !wavClip.isOpen())) { return; }

		isExplicitStop = false;

		if(getMediaTime() >= getDuration()) { setMediaTime(0); }

		platform.state = Player.STARTED;
		// This only matters if the app is the one that called for start.
		if(!Mobile.isPaused) { this.platform.applyVolume(); }
		wavClip.start();

		// Only track running players when unpaused, as pause/unpause logic calls
		// for start/stop
		if(!Mobile.isPaused)
		{
			synchronized (Manager.runningPlayers)
			{
				if (!Manager.runningPlayers.contains(this)) { Manager.runningPlayers.add(this); }
			}
		}
		else { return; } // Don't send listener events when paused.

		platform.notifyListeners(PlayerListener.STARTED, getMediaTime());
	}

	public void stop()
	{
		isExplicitStop = true;
		wavClip.stop();

		// Same idea as on start()
		if(!Mobile.isPaused)
		{
			synchronized (Manager.runningPlayers) { while (Manager.runningPlayers.remove(this)) { } }
		}
		else { return; } // Emulator Paused? Don't release the subsystem nor send event.

		platform.state = Player.PREFETCHED;
		platform.notifyListeners(PlayerListener.STOPPED, getMediaTime());
	}

	public void deallocate() { }

	public void close()
	{
		final Clip clip = this.wavClip;

		if (clip != null)
		{
			platform.ASYNC_DISPATCHER.submit(new Runnable() {
				@Override
				public void run() {
					try
					{
						clip.removeLineListener(WAVPlayer.this);
						if (clip.isRunning()) { clip.stop(); }
						if (clip.isOpen()) { clip.close(); }
					}
					catch (Exception e) { }
				}
			});
		}
		this.wavClip = null;
		tmpStream = null;
		wavHeaderData = null;
	}

	public void setLoopCount(int count)
	{
		/*
		 * Treat cases where an app wants this stream to loop continuously.
		 * Here, count = 1 means it should loop one time, whereas in j2me
		 * it appears that count = 1 means no loop at all, at least based
		 * on Gameloft games that set effects and some music with count = 1
		 */
		if(count == Clip.LOOP_CONTINUOUSLY) { numLoops = count; }
		else { numLoops = count-1; }
	}

	public long setMediaTime(long now)
	{
		if(now >= getDuration()) { wavClip.setMicrosecondPosition(getDuration()); }
		else if(now < 0) { wavClip.setMicrosecondPosition(0); }
		else { wavClip.setMicrosecondPosition(now);  }

		/*
		 * MicrosecondPosition doesn't guarantee perfect precision, so return the new
		 * effective position according to the stream.
		 */
		return getMediaTime();
	}

	public long getMediaTime() { return wavClip.getMicrosecondPosition(); }

	public long getDuration() { return  wavClip.getMicrosecondLength(); }

	public boolean isRunning() { return wavClip.isRunning(); }

	@Override
	public void update(LineEvent event)
	{
		if (Mobile.isPaused || isExplicitStop || wavClip == null) { return; }

		if (event.getType() == LineEvent.Type.STOP)
		{
			// Do this on a thread, otherwise we risk deadlocking on the Java
			// Sound EDT.
			platform.ASYNC_DISPATCHER.submit(new Runnable()
			{
				@Override
				public void run()
				{
					platform.state = Player.PREFETCHED;
					if (numLoops != 0)
					{
						platform.notifyListeners(PlayerListener.LOOPED, getMediaTime());
						if (numLoops > 0) { numLoops--; }
						start();
					}
					else
					{
						// Same idea as on start()
						synchronized (Manager.runningPlayers) { while (Manager.runningPlayers.remove(WAVPlayer.this)) { } }
						platform.notifyListeners(PlayerListener.END_OF_MEDIA, getMediaTime());
					}
				}
			});
		}
	}

	public int getDataSize() { return tmpStream != null ? tmpStream.length : 0; }
}
