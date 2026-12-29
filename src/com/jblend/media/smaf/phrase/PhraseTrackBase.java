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
package com.jblend.media.smaf.phrase;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.microedition.media.Manager;
import javax.microedition.media.Player;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformPlayer;

public abstract class PhraseTrackBase
{
	public static final int NO_DATA = 1;
	public static final int READY = 2;
	public static final int PLAYING = 3;
	public static final int PAUSED = 5;
	public static final int DEFAULT_VOLUME = 100;
	public static final int DEFAULT_PANPOT = 64;
	private static final int MAX_VOLUME = 127;

	private int ID;
	private boolean paused = false;
	protected Phrase phrase;
	protected AudioPhrase audioPhrase;
	protected Player player;
	protected PhraseTrackListener listener;

	protected PhraseTrackBase phraseSyncMaster;

	protected List<PhraseTrackBase> slavePhrases = new ArrayList<PhraseTrackBase>();

	private int volume = 100, panpot = 64;

	public PhraseTrackBase(int id) { ID = id; }

	public void play() { play(1); }

	public void play(int loop)
	{
		if(player == null) { return; }
		if(loop == 0) { loop = -1; } // Loop as 0 means infinite looping here

		// Armored Core 3 sets an already playing player to play again.
		if(player.getState() != Player.PREFETCHED) { return; }

		player.setLoopCount(loop);
		player.setMediaTime(0); // Play starts from the beginning of the track
		((PlatformPlayer)player).removePlayerListener(listener);
		((PlatformPlayer)player).addPlayerListener(listener);
		player.start();
		((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setPanpot(panpot);
		((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setLevel(volume);

		// Play any currently set slave phrases
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).play(loop); }
		paused = false;
	}

	public void stop()
	{
		if(player == null) { return; }

		player.stop();
		player.setMediaTime(0);
		paused = false;

		// Stop any currently set slave phrases
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).stop(); }
	}

	public void pause()
	{
		if(player == null) { return; }

		player.stop();
		paused = true;

		// Pause any currently set slave phrases
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).pause(); }
	}

	public void resume()
	{
		if(player == null) { return; }

		((PlatformPlayer)player).removePlayerListener(listener);
		((PlatformPlayer)player).addPlayerListener(listener);
		player.start();
		((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setPanpot(panpot);
		((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setLevel(volume);
		paused = false;

		// Resume any currently set slave phrases
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).resume(); }
	}

	public int getState()
	{
		if(paused) { return PAUSED; }
		else if(player == null || player.getState() == Player.CLOSED) { return NO_DATA; }
		else if(player.getState() <= Player.PREFETCHED) { return READY; }
		else { return PLAYING; }
	}

	public void setVolume(int value)
	{
		if(value < 0 || value > MAX_VOLUME) { throw new IllegalArgumentException("Value is out of range"); }

		volume = value;
		if(player != null) { ((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setLevel(volume); }
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).setVolume(value); }
	}

	public int getVolume() { return volume; }

	public void setPanpot(int value)
	{
		if(value < 0 || value > 127) { throw new IllegalArgumentException("Value is out of range"); }

		panpot = value;
		if(player != null) { ((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setPanpot(panpot); }
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).setPanpot(value); }
	}

	public int getPanpot() { return panpot; }

	public void mute(boolean mute)
	{
		if(player != null) { ((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).setMute(mute); }
		for(int i = 0; i < slavePhrases.size(); i++) { slavePhrases.get(i).mute(mute); }
	}

	public boolean isMute()
	{
		return player == null ? false : ((PlatformPlayer.volumeControl)player.getControl("VolumeControl")).isMuted();
	}

	public int getID() { return ID; }

	public void setEventListener(PhraseTrackListener l)
	{ 
		// Phrase listener is a single instance, so first we must remove the one that's currently there before adding another.
		if(player != null) { ((PlatformPlayer)player).removePlayerListener(listener); }
		listener = l;
	}

	public void setPhrase(Phrase p)
	{
		if(getState() == PLAYING) { throw new RuntimeException("Cannot set Phrase when the player is running"); }
		if(p == null) { throw new NullPointerException("Cannot set a null phrase"); }

		if(player != null) { player.close(); player = null; }
		
		try
		{
			phrase = p;
			player = Manager.createPlayer(new ByteArrayInputStream(phrase.getData()), "");
			player.prefetch();
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_WARNING, PhraseTrackBase.class.getName() + ": " + "Failed to create Player from phrase data :" + e.getMessage());
			throw new RuntimeException("Failed to create Player from phrase data");
		}
	}

	public void setAudioPhrase(AudioPhrase p)
	{
		if(getState() == PLAYING) { throw new RuntimeException("Cannot set AudioPhrase when the player is running"); }
		if(p == null) { throw new NullPointerException("Cannot set a null AudioPhrase"); }

		if(player != null) { player.close(); player = null; }

		try
		{
			audioPhrase = p;
			player = Manager.createPlayer(new ByteArrayInputStream(audioPhrase.getData()), "");
			player.prefetch();
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_WARNING, PhraseTrackBase.class.getName() + ": " + "Failed to create Player from phrase data :" + e.getMessage());
			throw new RuntimeException("Failed to create Player from phrase data");
		}
	}

	// The player can only contain a Phrase or an AudioPhrase at any given time
	public void removePhrase()
	{
		if(getState() == PLAYING) { throw new RuntimeException("Cannot remove Phrase when the player is running"); }
		if(player != null) { player.close(); }
		this.phrase = null;
	}

	public void removeAudioPhrase()
	{
		if(getState() == PLAYING) { throw new RuntimeException("Cannot remove AudioPhrase when the player is running"); }
		if(player != null) { player.close(); }
		this.audioPhrase = null;
	}


	// These are called by external classes and help with playback sync
	public void setPhraseSyncMaster(PhraseTrackBase master)
	{
		if(getState() == PLAYING || phraseSyncMaster != null || !slavePhrases.isEmpty()) { return; }
		phraseSyncMaster = master;
	}

	public PhraseTrackBase getPhraseSyncMaster() { return phraseSyncMaster; }

	public void addSlavePhrase(PhraseTrackBase slave) { slavePhrases.add(slave); }

	public void removeSlavePhrase(PhraseTrackBase slave) { slavePhrases.remove(slave); }

	
	// J_Phone's extensions
	public boolean isPlaying() { return getState() == PLAYING; }
}
