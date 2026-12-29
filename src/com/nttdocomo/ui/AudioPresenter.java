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
package com.nttdocomo.ui;

import com.nttdocomo.ui.impls.MediaSoundImpl;

import java.util.HashMap;
import java.util.Map;

import javax.microedition.media.Player;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformPlayer;

public class AudioPresenter implements MediaPresenter
{
	public static final int AUDIO_PLAYING = 1;
	public static final int AUDIO_STOPPED = 2;
	public static final int AUDIO_COMPLETE = 3;
	public static final int AUDIO_SYNC = 4;
	public static final int AUDIO_PAUSED = 5;
	public static final int AUDIO_RESTARTED = 6;
	public static final int AUDIO_LOOPED = 7;

	public static final int ATTR_SYNC_OFF = 0;
	public static final int ATTR_SYNC_ON = 1;

	public static final int SYNC_MODE = 2;
	public static final int TRANSPOSE_KEY = 3;
	public static final int SET_VOLUME = 4;
	public static final int CHANGE_TEMPO = 5;
	public static final int LOOP_COUNT = 6;

	public static final int PRIORITY = 1;
	public static final int NORM_PRIORITY = 5;
	public static final int MIN_PRIORITY = 1;
	public static final int MAX_PRIORITY = 10;

	public static final int MIN_OPTION_ATTR = 128;
	public static final int MAX_OPTION_ATTR = 255;

	protected static final int MIN_VENDOR_ATTR = 64;
	protected static final int MAX_VENDOR_ATTR = 127;

	protected static final int MIN_VENDOR_AUDIO_EVENT = 64;
	protected static final int MAX_VENDOR_AUDIO_EVENT = 127;

	private static int curPort = 0;
	private static final Object portLock = new Object();
	private static Map<Integer, AudioPresenter> activePorts = new HashMap<Integer, AudioPresenter>();

	private MediaData mediaData = null;
	private MediaSoundImpl mediaSound = null;
	private MediaListener listener = null;

	private volatile int priority = NORM_PRIORITY;
	private int loopCount = 1, volume = 100, tempo = 100; // Tempo is in % of normal rate
	
	private int port = -1;

	// Flag for EOM player signals. This is needed because it seems DoJa rewinds
	// media back to the start when it reaches END_OF_MEDIA... at least according
	// to Taiko no Tatsujin for Star.
	private volatile boolean mediaFinished = false;

	protected AudioPresenter() { }

	public static AudioPresenter getAudioPresenter()
	{
		if(Mobile.DoJaVersion < 30) { return getAudioPresenter(0); } // DoJa < 3.0 only plays a single source here
		else if(Mobile.DoJaVersion < 35) { return getAudioPresenter(-1); } // DoJa < 3.5, sources without a port are mutually exclusive, but don't override other used ports.
		else // DoJa >= 3.5 can assign sounds to a new port, and only recycle a port if they're all in use
		{
			if((Mobile.DoJaVersion == 35 && curPort == 2) || (Mobile.DoJaVersion >= 40 && curPort == 4)) { curPort = 0; }
			return getAudioPresenter(curPort++);
		}
	}

	public static AudioPresenter getAudioPresenter(int port)
	{
		/* DoJa < 4.0 only supports up to 2 simultaneous sources, while DoJa 4.0 specifies
		 * that up to 4 simultaneous sources can play at any given time. I'm not sure if 5.0,
		 * 5.1 or Star allow for more than that, so 4 ports will be the max for now. */
		if((Mobile.DoJaVersion <= 35 && port >= 2) || (Mobile.DoJaVersion >= 40 && port >= 4))
		{ throw new UIException(UIException.NO_RESOURCES, "This port is not available"); }

		// Port gets saved in the instance itself, that way we can manage
		// ports during playback (pausing/stopping releases that port from other
		// media assigned to it, playing/resuming claims this port to it, if
		// nothing is playing or its priority is higher than what's currently
		// there)
		AudioPresenter presenter = new AudioPresenter();
		presenter.port = port;
		return presenter;
	}

	public static AudioTrackPresenter getAudioTrackPresenter() { return new AudioTrackPresenter(); }

	public MediaResource getMediaResource()
	{
		if(mediaSound != null) { return mediaSound; }
		else if(mediaData != null) { return mediaData; }

		return null;
	}

	public Audio3D getAudio3D()
	{
		Mobile.log(Mobile.LOG_WARNING, AudioPresenter.class.getName() + ": " + "getAudio3D (not implemented)");
		return new Audio3D();
	}

	public void play() { play(0); }

	public void play(int time)
	{
		if((mediaSound == null && mediaData == null) ||
			(mediaSound != null && !mediaSound.isDisposed() && mediaSound.getPlayer().getState() < Player.REALIZED) // ||
			/* (mediaData != null && mediaSound.getPlayer.getState() < Player.REALIZED)  TODO*/
		)
		{ throw new UIException(UIException.ILLEGAL_STATE, "Player is in an invalid state"); }
		if(time < 0) { throw new IllegalArgumentException("Invalid value received for time");}

		// See if we can claim the port for this player first.
		if(!retrieveAvailablePort()) { return; }
		
		// If media is playing, it must be stopped first
		if(mediaSound.getPlayer().getState() >= Player.STARTED) { mediaSound.getPlayer().stop(); }
		if(mediaSound.getPlayer().getState() >= Player.REALIZED) { mediaSound.getPlayer().setMediaTime(time * 1000); }
		if(mediaSound.getPlayer().getState() >= Player.REALIZED && mediaSound.getPlayer().getState() < Player.STARTED) { mediaSound.getPlayer().setLoopCount(loopCount); }
		((PlatformPlayer)mediaSound.getPlayer()).removePlayerListener(listener);
		((PlatformPlayer)mediaSound.getPlayer()).addPlayerListener(listener);
		((PlatformPlayer)mediaSound.getPlayer()).setDoJaPresenter(this);
		((PlatformPlayer)mediaSound.getPlayer()).setDoJaRestartPending(false);
		mediaFinished = false;
		mediaSound.getPlayer().start();
		if(mediaSound.getPlayer().getState() >= Player.STARTED)
		{
			((PlatformPlayer.volumeControl)mediaSound.getPlayer().getControl("VolumeControl")).setLevel(volume);
			((PlatformPlayer.tempoControl)mediaSound.getPlayer().getControl("TempoControl")).setRate(tempo*1000); // javax' tempoControl operates in the thousands for rate
		}
		else { releasePort(); }
	}

	public void stop()
	{
		if ((mediaSound == null && mediaData == null) || mediaSound.getPlayer().getState() < Player.STARTED) { return; }
		if((mediaSound != null && mediaSound.isDisposed()))
		{ throw new UIException(UIException.ILLEGAL_STATE, "Player is in an invalid state"); }
		
		releasePort();
		mediaSound.getPlayer().stop();
		if(mediaSound.getPlayer().getState() >= Player.REALIZED) { mediaSound.getPlayer().setMediaTime(0); }
	}

	// Despite the name, this is actually a resume call
	public void restart()
	{
		if((mediaSound == null && mediaData == null) ||
			(mediaSound != null && !mediaSound.isDisposed() && mediaSound.getPlayer().getState() < Player.REALIZED) // ||
			/* (mediaData != null && mediaSound.getPlayer.getState() < Player.REALIZED)  TODO*/
		)
		{ throw new UIException(UIException.ILLEGAL_STATE, "Player is in an invalid state"); }

		if(!retrieveAvailablePort()) { return; }

		((PlatformPlayer)mediaSound.getPlayer()).removePlayerListener(listener);
		((PlatformPlayer)mediaSound.getPlayer()).addPlayerListener(listener);
		((PlatformPlayer)mediaSound.getPlayer()).setDoJaPresenter(this);
		((PlatformPlayer)mediaSound.getPlayer()).setDoJaRestartPending(true);
		mediaFinished = false;
		mediaSound.getPlayer().start();
		if(mediaSound.getPlayer().getState() >= Player.STARTED)
		{
			((PlatformPlayer.volumeControl)mediaSound.getPlayer().getControl("VolumeControl")).setLevel(volume);
			((PlatformPlayer.tempoControl)mediaSound.getPlayer().getControl("TempoControl")).setRate(tempo*1000); // javax' tempoControl operates in the thousands for rate
		}
		else { releasePort(); }
	}

	public void pause()
	{
		if((mediaSound == null && mediaData == null) ||
			(mediaSound != null && !mediaSound.isDisposed() && mediaSound.getPlayer().getState() < Player.REALIZED) // ||
			/* (mediaData != null && mediaSound.getPlayer.getState() < Player.REALIZED)  TODO*/
		)
		{ throw new UIException(UIException.ILLEGAL_STATE, "Player is in an invalid state"); }

		// TODO: Do paused players still occupy a port? DoJa spec doesn't
		// specify and releasing should be safe here, but not sure if it
		// matches real device behavior
		releasePort();
		mediaSound.getPlayer().stop();
	}

	public int getCurrentTime()
	{ 
		if(mediaSound.getPlayer() == null || mediaSound.getPlayer().getState() == Player.CLOSED) { return 0; }
		if(mediaFinished) { return 0; } // A finished sound rewinds to the start.
		return (int) (mediaSound.getPlayer().getMediaTime() / 1000);
	}

	public int getTotalTime() { return mediaSound.getPlayer() == null || mediaSound.getPlayer().getState() == Player.CLOSED ? 0 : (int) (mediaSound.getPlayer().getDuration() / 1000); }

	public void setData(MediaData data)
	{
		Mobile.log(Mobile.LOG_WARNING, AudioPresenter.class.getName() + ": " + "setData called (not implemented)");
		this.mediaData = data;
	}

	public void setSound(MediaSound sound) { this.mediaSound = (MediaSoundImpl) sound; }

	public void setAttribute(int attribute, int value)
	{
		switch (attribute)
		{
			case PRIORITY:
				if(Mobile.DoJaVersion < 20) { throw new IllegalArgumentException("PRIORITY attribute doesn't exist on DoJa < 2.0"); }
				if(value < MIN_PRIORITY || value > MAX_PRIORITY) { throw new IllegalArgumentException("Invalid priority value: " + value); }
				Mobile.log(Mobile.LOG_DEBUG, AudioPresenter.class.getName() + ": " + "setPriority:" + value);
				this.priority = value;
				break;
			case SYNC_MODE:
				if(value != ATTR_SYNC_OFF && value != ATTR_SYNC_ON) { throw new IllegalArgumentException("Invalid sync mode value: " + value); }
				Mobile.log(Mobile.LOG_WARNING, AudioPresenter.class.getName() + ": " + "setSyncMode (not implemented):" + (value == 1));
				break;
			case TRANSPOSE_KEY:
				Mobile.log(Mobile.LOG_WARNING, AudioPresenter.class.getName() + ": " + "transposeKey (not implemented):" + value);
				//setTransposeKey(value); // TODO
				break;
			case CHANGE_TEMPO:
				Mobile.log(Mobile.LOG_DEBUG, AudioPresenter.class.getName() + ": " + "changeTempo:" + value);
				tempo = value;
				if(mediaSound != null && !mediaSound.isDisposed()) { ((PlatformPlayer.tempoControl)mediaSound.getPlayer().getControl("TempoControl")).setRate(tempo*1000); }
				break;
			case SET_VOLUME:
				if(Mobile.DoJaVersion < 30) { throw new IllegalArgumentException("SET_VOLUME attribute doesn't exist on DoJa < 3.0"); }
				Mobile.log(Mobile.LOG_DEBUG, AudioPresenter.class.getName() + ": " + "setVolume:" + value);
				volume = value;
				if(mediaSound != null && !mediaSound.isDisposed()) { ((PlatformPlayer.volumeControl)mediaSound.getPlayer().getControl("VolumeControl")).setLevel(volume); }
				break;
			case LOOP_COUNT:
				Mobile.log(Mobile.LOG_DEBUG, AudioPresenter.class.getName() + ": " + "setLoopCount:" + value);
				loopCount = value;
				break;
			default:
				throw new IllegalArgumentException("Invalid attribute: " + attribute);
		}
	}

	public void setMediaListener(MediaListener listener)
	{ 
		// DoJa listener is a single instance, so first we must remove the one that's currently there before adding another.
		if(mediaSound != null && !mediaSound.isDisposed()) { ((PlatformPlayer)mediaSound.getPlayer()).removePlayerListener(this.listener); }
		this.listener = listener;
	}

	public void setSyncEvent(int channel, int key)
	{
		Mobile.log(Mobile.LOG_WARNING, AudioPresenter.class.getName() + ": " + "setSyncEvent not implemented. channel: " + channel + " key:" + key);
	}

	private boolean retrieveAvailablePort()
	{
		AudioPresenter prevToStop = null;
		synchronized (portLock)
		{
			AudioPresenter prev = activePorts.get(port);
			if (prev != null && prev != this)
			{
				MediaSoundImpl prevSound = prev.mediaSound;
				Player prevPlayer = (prevSound != null && !prevSound.isDisposed()) ? prevSound.getPlayer() : null;
				boolean prevActive = prevPlayer != null && prevPlayer.getState() >= Player.STARTED;
				if (prevActive && prevPlayer != mediaSound.getPlayer())
				{
					// Per spec, if this player has lower priority than
					// whatever is in the port right now, this player's start
					// or resume request is ignored.
					if (this.priority < prev.priority) { return false; }
					prevToStop = prev;
				}
			}
			activePorts.put(port, this);
		}
		
		if (prevToStop != null)
		{
			MediaSoundImpl prevSound = prevToStop.mediaSound;
			if (prevSound != null && !prevSound.isDisposed())
			{
				Player prevPlayer = prevSound.getPlayer();
				if (prevPlayer != null && prevPlayer != mediaSound.getPlayer() && prevPlayer.getState() >= Player.STARTED)
				{
					prevPlayer.stop();
					if (prevPlayer.getState() >= Player.REALIZED) { prevPlayer.setMediaTime(0); }
				}
			}
		}
		return true;
	}

	private void releasePort()
	{
		synchronized (portLock)
		{
			if (activePorts.get(port) == this) { activePorts.remove(port); }
		}
	}

	// Called by PlatformPlayer on END_OF_MEDIA, meaning this media must rewind.
	public void notifyMediaCompleted() { mediaFinished = true; }

	// Called by PlatformPlayer when the underlying player starts playing (emitted
	// on loops due to how MIDP works).
	public void notifyMediaStarted() { mediaFinished = false; }
}
