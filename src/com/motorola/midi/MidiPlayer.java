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

package com.motorola.midi;

import java.io.InputStream;

import javax.microedition.media.MediaException;
import javax.microedition.media.Player;
import javax.microedition.media.control.MIDIControl;

import org.recompile.mobile.Mobile;

import com.siemens.mp.media.Manager;

public class MidiPlayer {

	private static Player player;
	private static MIDIControl effects;
    public static final int PLAY_CONTINUOUS = 1;
    public static final int PLAY_ONCE = 0;

	public MidiPlayer() 
	{
		// TODO Auto-generated constructor stub
	}

	public static void play(String filename, int mode)
	{
      if (mode != PLAY_ONCE && mode != PLAY_CONTINUOUS)
      {
           throw new IllegalArgumentException("Invalid mode: " + mode);
      }
	  try
	  {
		InputStream mid = Mobile.getPlatform().loader.getMIDletResourceAsStream(filename);
		if (mid != null) 
		{
		   player = Manager.createPlayer(mid, "audio/midi");
		   player.prefetch();
		   if (mode == PLAY_CONTINUOUS)
		   {
			   player.setLoopCount(-1);
		   }
		   else
		   {
			   player.setLoopCount(1);
		   }
		   player.start();
		}

	  }
	  catch (Exception e)
	  {
		Mobile.log(Mobile.LOG_WARNING, MidiPlayer.class.getPackage().getName() + "." + MidiPlayer.class.getSimpleName() + ": " + "Failed to play MIDI:" + e.getMessage());
		e.printStackTrace();
	  }

	}

	public static void stop()
	{
		if(player != null)
		{
			player.stop();
			player.close();
		}
		if(effects != null)
		{
			effects = null;
		}
	}

	public static void playEffect(int note,int key_pressure,int channel_vol,int instrument,int channel) throws java.lang.IllegalStateException, java.lang.IllegalArgumentException
	{
		if(player == null)
		{
		 try
		 {
			player = Manager.createPlayer(Manager.MIDI_DEVICE_LOCATOR);
		 }
		 catch (MediaException e)
		 {
			Mobile.log(Mobile.LOG_WARNING, MidiPlayer.class.getPackage().getName() + "." + MidiPlayer.class.getSimpleName() + ": " + "Failed to play Effect:" + e.getMessage());
			e.printStackTrace();
		 }

		}
		effects = (MIDIControl) player.getControl("javax.microedition.media.control.MIDIControl");
	    effects.shortMidiEvent(MIDIControl.PROGRAM_CHANGE | channel, instrument, 0);
	    effects.shortMidiEvent(MIDIControl.CONTROL_CHANGE | channel, 0x07, channel_vol);
	    effects.shortMidiEvent(MIDIControl.NOTE_ON | channel, note, key_pressure);
	}
}
