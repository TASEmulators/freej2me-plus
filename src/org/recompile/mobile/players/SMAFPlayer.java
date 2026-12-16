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

import java.io.InputStream;

import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MetaEventListener;
import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiChannel;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import javax.sound.midi.Track;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineListener;

import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformPlayer;

public class SMAFPlayer extends BasicPlayer implements MetaEventListener, LineListener
{
	// For SMAF, the Sequenced data will dictate player events
	public Sequencer midi;
	public Synthesizer synthesizer;
	public CustomMIDIReceiver receiver;
	int dataSize = 0;

	private int synthIdx = -1;
	private boolean synthReserved = false;

	private Sequence midiSequence;
	private boolean hasMidiPlaybackEvents = false;

	private volatile int numLoops = 0;
	private volatile boolean isExplicitStop = false;
	private long curTime = 0;
	private boolean sequencerLoopConfigured = false;

	// Meanwhile, sampled data will be treated like "additional" instruments
	private boolean isPlaying = false;
	private AudioInputStream[] wavStreams = null;
	public Clip[] wavClips = null;
	private final Object pcmClipLock = new Object();

	// Used by MLDPlayer
	private long pendingLoopStart = 0;
	private long pendingLoopEnd = -1;
	private int pendingLoopCount = 0;

	public SMAFPlayer(InputStream midiStream, InputStream[] wavStreams)
	{
		try
		{
			dataSize += midiStream.available();
			midiSequence = MidiSystem.getSequence(midiStream);
			hasMidiPlaybackEvents = hasMidiPlaybackEvents(midiSequence);
			if (wavStreams != null && wavStreams.length > 0)
			{
				this.wavStreams = new AudioInputStream[wavStreams.length];
				for (int i = 0; i < wavStreams.length; i++)
				{
					if (wavStreams[i] == null) { continue; }
					dataSize += wavStreams[i].available();
					this.wavStreams[i] = AudioSystem.getAudioInputStream(wavStreams[i]);
				}
			}
			PlatformPlayer.addPlayerToStack(null, null, null, this);
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, SMAFPlayer.class.getName() + ": " + ": Couldn't load SMAF data: " + e.getMessage());
			e.printStackTrace();
		}
	}

	@Override
	public void realize() { platform.state = Player.REALIZED; }

	@Override
	public void prefetch()
	{
		try
		{
			if (!hasMidiPlaybackEvents && !hasPcmStreams())
			{
				platform.state = Player.PREFETCHED;
				return;
			}

			configurePlayback();

			synchronized (pcmClipLock)
			{
				if (wavStreams != null && wavClips == null) { wavClips = new Clip[wavStreams.length]; }
			}

			platform.state = Player.PREFETCHED;
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, SMAFPlayer.class.getName() + ": " + ": Could not prefetch: " + e.getMessage());
			platform.state = Player.UNREALIZED;
			e.printStackTrace();
		}
	}

	@Override
	public void start()
	{
		if (Mobile.isPaused && (!isPlaying || !synthReserved || midi == null || midi.getSequence() == null)) { return; }

		isExplicitStop = false;
		try
		{
			if ((hasMidiPlaybackEvents || hasPcmStreams()) && (!synthReserved || midi.getSequence() == null))
			{
				prepareMidiSubsystem();
			}

			synchronized (this.midi)
			{
				// These only matter when the app is the one issuing this call.
				if(!Mobile.isPaused)
				{
					if (this.midi.isRunning()) { this.midi.stop(); }

					this.midi.setSequence(midiSequence);
					if (sequencerLoopConfigured)
					{
						applySequencerLoop();
					}
					else
					{
						this.midi.setLoopCount(0);
						this.midi.setLoopStartPoint(0);
						this.midi.setLoopEndPoint(-1);
					}
				}

				this.midi.removeMetaEventListener(this);
				this.midi.addMetaEventListener(this);

				// If mediaTime >= getDuration, we should start playing from the beginning
				if(curTime >= getDuration()) { setMediaTime(0); }
				else { setMediaTime(curTime); } // Else, resume from where it stopped

				platform.state = Player.STARTED;
				// This only matters if the app is the one that called for start.
				if(!Mobile.isPaused) { this.platform.applyVolume(); }
				this.midi.start();
			}

			isPlaying = true;

			// Only track running players when unpaused, as pause/unpause logic calls
			// for start/stop
			if(!Mobile.isPaused)
			{
				synchronized (Manager.runningPlayers)
				{
					if (!Manager.runningPlayers.contains(this)) { Manager.runningPlayers.add(this); }
				}
			}
			else { return; } // Don't send listener events.
			
			platform.notifyListeners(PlayerListener.STARTED, getMediaTime());
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, SMAFPlayer.class.getName() + ": " + ": Failed to start SMAF: " + e.getMessage());
			e.printStackTrace();
		}
	}

	@Override
	public void stop()
	{
		isExplicitStop = true;
		
		stopPcmClips();

		curTime = getMediaTime();

		// Same idea as on start()
		if(!Mobile.isPaused)
		{
			synchronized (Manager.runningPlayers) { while (Manager.runningPlayers.remove(this)) { } }
		}
		else { return; } // Emulator Paused? Don't release the subsystem nor send event.

		releaseMidiSubsystem();

		isPlaying = false;
		platform.state = Player.PREFETCHED;
		platform.notifyListeners(PlayerListener.STOPPED, curTime);
	}

	@Override
	public void deallocate()
	{
		stop();

		// Do this on a thread, otherwise we risk deadlocking on the Java
		// Sound EDT.
		platform.ASYNC_DISPATCHER.submit(new Runnable()
		{
			@Override
			public void run()
			{
				if (wavClips != null)
				{
					for (int i = 0; i < wavClips.length; i++)
					{
						if (wavClips[i] != null)
						{
							wavClips[i].close();
							wavClips[i] = null;
						}
					}
					wavClips = null;
				}
			}
		});
	}

	@Override
	public void close()
	{
		deallocate();
		midiSequence = null;

		synchronized (pcmClipLock)
		{
			if (wavStreams != null)
			{
				for (int i = 0; i < wavStreams.length; i++) { wavStreams[i] = null; }
			}
		}
	}

	private void prepareMidiSubsystem()
	{
		if (!synthReserved)
		{
			this.synthIdx = Manager.retrieveAvailableSynthIndex();
			this.synthesizer = Manager.exclusiveSynths[synthIdx];
			this.receiver = Manager.exclusiveReceivers[synthIdx];
			this.midi = Manager.exclusiveSequencers[synthIdx];
			this.midi.setMicrosecondPosition(0);
			this.synthReserved = true;
		}
	}

	private void releaseMidiSubsystem()
	{
		if (synthReserved)
		{
			synchronized (this.midi)
			{
				// We need to reset the channels and controller upon release,
				// as sequenced tracks may change the channel's state.
				MidiChannel[] channels = this.synthesizer.getChannels();
				for (int i = 0; i < channels.length; i++)
				{
					// To do that, we just emit the respective Control Changes.
					channels[i].allSoundOff();         // Cut off lingering audio instantly (CC 120)
					channels[i].resetAllControllers(); // Reset Pitch Bend, Expression, Pan (CC 121)
					channels[i].controlChange(7, 127); // Reset Channel Volume back to full (CC 7)
				}
				
				this.midi.setLoopCount(0);
				this.midi.setLoopStartPoint(0);
				this.midi.setLoopEndPoint(-1);
				Manager.releaseSynthIndex(synthIdx);
				synthReserved = false;
				this.midi.removeMetaEventListener(this);
				this.midi = null;
				this.synthesizer = null;
				this.receiver = null;
				this.synthIdx = -1;
			}
		}
	}

	protected void playPcmStream(int pcmIndex, int velocity)
	{
		if (isExplicitStop || Mobile.isPaused) { return; }

		Clip target = null;
		AudioInputStream stream = null;
		boolean open = false;

		synchronized (pcmClipLock)
		{
			if (wavStreams == null || wavClips == null || pcmIndex < 0 || pcmIndex >= wavClips.length || wavStreams[pcmIndex] == null) { return; }
			target = wavClips[pcmIndex];
			if (target == null || !target.isOpen())
			{
				stream = wavStreams[pcmIndex];
				open = true;
			}
		}

		try
		{
			if (open)
			{
				Clip newClip = AudioSystem.getClip();
				newClip.addLineListener(this);
				stream.reset();
				newClip.open(stream);

				Clip prevClip = null;
				synchronized (pcmClipLock)
				{
					if (wavClips == null || pcmIndex < 0 || pcmIndex >= wavClips.length || isExplicitStop)
					{
						prevClip = newClip;
						target = null;
					}
					else
					{
						prevClip = wavClips[pcmIndex];
						wavClips[pcmIndex] = newClip;
						target = newClip;
					}
				}

				if (prevClip != null && prevClip != newClip) { prevClip.close(); }
			}

			if (target != null)
			{
				if (target.isRunning()) { target.stop(); }
				
				target.setFramePosition(0);

				FloatControl volumeControl = (FloatControl) target.getControl(FloatControl.Type.MASTER_GAIN);
				float dB = -30.0f + ((velocity / 127.0f) * 30.0f);
				if (dB > volumeControl.getMaximum()) { dB = volumeControl.getMaximum(); }
				if (dB < volumeControl.getMinimum()) { dB = volumeControl.getMinimum(); }
				volumeControl.setValue(dB);

				target.start();
			}
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, SMAFPlayer.class.getName() + ": Failed playing PCM stream: " + e.getMessage());
		}
	}

	@Override
	public void setLoopCount(int count)
	{
		/*
		 * Treat cases where an app wants this stream to loop continuously.
		 * Here, count = 1 means it should loop one time, whereas in j2me
		 * it appears that count = 1 means no loop at all, at least based
		 * on Gameloft games that set effects and some music with count = 1
		 */
		if (count == Clip.LOOP_CONTINUOUSLY) { numLoops = count; }
		else { numLoops = count - 1; }
	}

	@Override
	public long setMediaTime(long now)
	{
		if (now >= getDuration()) { now = getDuration(); }
		else if (now < 0) { now = 0; }

		curTime = now;

		try
		{
			synchronized (pcmClipLock)
			{
				if (wavClips != null)
				{
					for (int i = 0; i < wavClips.length; i++)
					{
						if (wavClips[i] != null) { wavClips[i].setMicrosecondPosition(0); }
					}
				}
				
				if (this.midi != null)
				{
					synchronized (this.midi)
					{
						this.midi.setMicrosecondPosition(now);
					}
				}
			}
		}
		catch (Exception e)
		{
		Mobile.log(Mobile.LOG_ERROR, SMAFPlayer.class.getName() + ": " + ": Failed to set position: " + e.getMessage());
		}

		/*
		 * MicrosecondPosition doesn't guarantee perfect precision, so return the new
		 * effective position according to the stream.
		 */
		return getMediaTime();
	}

	@Override
	public long getMediaTime()
	{
		synchronized(pcmClipLock)
		{
			if (this.midi != null)
			{
				curTime = this.midi.getMicrosecondPosition();
			}
		}
		return curTime;
	}

	@Override
	public long getDuration()
	{
		if (midiSequence != null) { return midiSequence.getMicrosecondLength(); }
		return Player.TIME_UNKNOWN;
	}

	@Override
	public boolean isRunning() { return isPlaying; }

	public Sequence getSequence() { return midiSequence; }

	protected long getSequenceTick()
	{
		synchronized(pcmClipLock)
		{
			if (this.midi != null)
			{
				return this.midi.getTickPosition();
			}
		}

		return 0L;
	}

	public void setSequence(InputStream sequence)
	{
		try
		{
			midiSequence = MidiSystem.getSequence(sequence);
			hasMidiPlaybackEvents = hasMidiPlaybackEvents(midiSequence);
			sequencerLoopConfigured = false;
			pendingLoopStart = 0;
			pendingLoopEnd = -1;
			pendingLoopCount = 0;
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, SMAFPlayer.class.getName() + ": " + ": Failed to set MIDI sequence: " + e.getMessage());
		}
	}

	private boolean hasPcmStreams()
	{
		synchronized (pcmClipLock)
		{
			if (wavStreams == null) { return false; }
			for (int i = 0; i < wavStreams.length; i++)
			{
				if (wavStreams[i] != null) { return true; }
			}
			return false;
		}
	}

	private boolean hasMidiPlaybackEvents(Sequence sequence)
	{
		if (sequence == null) { return false; }
		Track[] tracks = sequence.getTracks();
		for (int t = 0; t < tracks.length; t++)
		{
			Track track = tracks[t];
			for (int i = 0; i < track.size(); i++)
			{
				MidiEvent event = track.get(i);
				if (!(event.getMessage() instanceof ShortMessage)) { continue; }
				ShortMessage message = (ShortMessage) event.getMessage();
				if (message.getCommand() == ShortMessage.NOTE_ON && message.getData2() > 0) { return true; }
			}
		}
		return false;
	}

	protected void stopPcmClips()
	{
		synchronized (pcmClipLock)
		{
			if (this.midi != null)
			{
				synchronized (this.midi)
				{
					if (this.midi.isRunning()) { this.midi.stop(); }
					this.midi.removeMetaEventListener(this);
				}
			}
			
			if (wavClips == null) { return; }
			for (int i = 0; i < wavClips.length; i++)
			{
				if (wavClips[i] == null) { continue; }
				wavClips[i].stop();
			}
		}
	}

	// Also used by MLDPlayer
	protected void setLoop(long loopStartTick, long loopEndTick, int repeatCount)
	{
		sequencerLoopConfigured = true;
		pendingLoopStart = loopStartTick;
		pendingLoopEnd = loopEndTick;
		pendingLoopCount = repeatCount < 0 ? Sequencer.LOOP_CONTINUOUSLY : repeatCount;

		if (this.midi != null)
		{
			synchronized (this.midi)
			{
				applySequencerLoop();
			}
		}
	}

	private void applySequencerLoop()
	{
		long tickLength = this.midi.getTickLength();
		long startTick = Math.max(0L, pendingLoopStart);
		long endTick = pendingLoopEnd;
		if (tickLength > 0L && startTick >= tickLength) { startTick = 0L; }
		if (endTick >= 0L && (endTick <= startTick || (tickLength > 0L && endTick > tickLength))) { endTick = -1L; }
		this.midi.setLoopEndPoint(-1L);
		this.midi.setLoopStartPoint(startTick);
		this.midi.setLoopEndPoint(endTick);
		this.midi.setLoopCount(pendingLoopCount);
	}

	protected void configurePlayback() throws InvalidMidiDataException { }

	protected void onMeta(MetaMessage meta)
	{
		if (meta.getType() == 0x7F) // Special PCM Trigger Event (0x7F)
		{
			byte[] data = meta.getData();
			int pcmIndex = data[0] & 0xFF;
			int velocity = data[1] & 0xFF;

			playPcmStream(pcmIndex, velocity);
		}
	}

	@Override
	public void meta(MetaMessage meta)
	{
		if (Mobile.isPaused || isExplicitStop || midi == null) { return; }

		onMeta(meta);
		if (meta.getType() == 0x2F) // END_OF_MEDIA
		{
			// Same as above, don't risk deadlocking on the Sound EDT.
			platform.ASYNC_DISPATCHER.submit(new Runnable()
			{
				@Override
				public void run()
				{
					if (isExplicitStop || midi == null) { return; }

					curTime = getMediaTime();

					isPlaying = false;
					platform.state = Player.PREFETCHED;

					if (sequencerLoopConfigured)
					{
						synchronized (Manager.runningPlayers) { while (Manager.runningPlayers.remove(SMAFPlayer.this)) { } }
						releaseMidiSubsystem();
						platform.notifyListeners(PlayerListener.END_OF_MEDIA, curTime);
					}
					else if (numLoops != 0)
					{
						platform.notifyListeners(PlayerListener.LOOPED, curTime);
						if (numLoops > 0) { numLoops--; }
						start();
					}
					else
					{
						synchronized (Manager.runningPlayers) { while (Manager.runningPlayers.remove(SMAFPlayer.this)) { } }
						releaseMidiSubsystem();
						platform.notifyListeners(PlayerListener.END_OF_MEDIA, curTime);
					}
				}
			});
		}
	}

	@Override
	public void update(LineEvent event)
	{
		if (Mobile.isPaused || isExplicitStop) { return; }

		if (event.getType() == LineEvent.Type.STOP)
		{
			final Clip clip = (Clip) event.getLine();

			// Same as above, don't risk deadlocking on the Sound EDT.
			PlatformPlayer.ASYNC_DISPATCHER.submit(new Runnable()
			{
				@Override
				public void run()
				{
					if (isExplicitStop) { return; }

					boolean closeClip = false;
					
					synchronized (pcmClipLock)
					{
						if (clip.isOpen() && !clip.isRunning() && clip.getFramePosition() >= clip.getFrameLength())
						{
							if (wavClips != null)
							{
								for (int i = 0; i < wavClips.length; i++)
								{
									if (wavClips[i] == clip)
									{
										wavClips[i] = null;
										closeClip = true;
										break;
									}
								}
							}
						}

						if (closeClip) { clip.close(); }
					}
				}
			});
		}
	}

	public int getDataSize() { return dataSize; }
}
