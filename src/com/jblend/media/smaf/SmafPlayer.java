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
package com.jblend.media.smaf;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;

import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;

import com.jblend.media.MediaData;
import com.jblend.media.MediaImageOperator;
import com.jblend.media.MediaPlayer;
import com.jblend.media.MediaPlayerListener;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.PlatformPlayer;

public class SmafPlayer extends MediaPlayer implements MediaImageOperator
{
	private PlatformPlayer player;
	private PlayerListener bridge;
	private int state = NO_DATA;

	public SmafPlayer() { }

	public SmafPlayer(byte[] data) { setData(new SmafData(data)); }

	public SmafPlayer(SmafData data) { setData(data); }

	public synchronized void setData(MediaData data)
	{
		if (player != null)
		{
			player.close();
			player = null;
		}
		if(data == null) { this.state = NO_DATA; return; }
		
		player = new PlatformPlayer(new ByteArrayInputStream(((SmafData)data).getData()), "");
		player.prefetch();
		if(player != null) { player.setJBlendMediaPlayer(this); }
		this.state = (player != null) ? READY : NO_DATA;
	}

	public synchronized void setData(SmafData data) { setData((MediaData) data); }

	public synchronized void play() { play(1); }

	public synchronized void play(boolean isRepeat) { play(isRepeat ? -1 : 1); }

	public synchronized void play(int count)
	{
		if (state == NO_DATA) { return; }

		if (player != null)
		{
			// If already playing, stop, then play back from the start
			if (state == PLAYING) { player.stop(); }

			// Didn't find a documentation for this yet, but for safety: count as 0 plays once.
			if(count == 0) { count++; }
			
			player.setMediaTime(0);
			player.setLoopCount(count);
			player.start();
		}
	}

	public synchronized void stop()
	{
		if (player != null)
		{
			try
			{
				player.stop();
				player.setMediaTime(0);
			}
			catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, SmafPlayer.class.getName() + ": could not stop playback: " + e.getMessage()); }
		}

		// State must be READY here, Donald Truck Tour needs it so.
		this.state = READY;
	}

	public synchronized void pause()
	{
		if (state != PLAYING) { return; }
		
		if (player != null)
		{
			try { player.stop(); }
			catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, SmafPlayer.class.getName() + ": could not pause playback: " + e.getMessage()); }
		}
	}

	public synchronized void resume()
	{
		if (state != PAUSED) { return; }
		if (player != null)
		{
			try { player.start(); }
			catch (Exception e) { Mobile.log(Mobile.LOG_ERROR, SmafPlayer.class.getName() + ": could not resume playback: " + e.getMessage()); }
		}
	}

	public void setState(int state) { this.state = state; }
	
	public int getState() { return state; }

	public synchronized void addMediaPlayerListener(MediaPlayerListener l) { player.addMediaPlayerListener(l); }

	public synchronized void removeMediaPlayerListener(MediaPlayerListener l) { player.removeMediaPlayerListener(l); }

	// SMAF Image is not supported at all yet.

	public int getX() { return 0; }

	public int getY() { return 0; }

	public int getWidth() { return 0; }

	public int getHeight() { return 0; }

	public void setBounds(int x, int y, int width, int height) { }

	public int getOriginX() { return 0; }

	public int getOriginY() { return 0; }

	public void setOrigin(int offset_x, int offset_y) { }

	public int getMediaWidth() { return 0; }

	public int getMediaHeight() { return 0; }
}
