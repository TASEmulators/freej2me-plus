package com.motorola.midi;

import java.io.InputStream;

import javax.microedition.media.Player;

import org.recompile.mobile.Mobile;

import com.siemens.mp.media.Manager;

public class MidiPlayer {
	
	private static Player player;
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
		// TODO Auto-generated catch block
		e.printStackTrace();
	  }
		 
	}
	
	public static void stop() 
	{
		if(player != null) 
		{
			player.stop();
		}
	}
	
	public static void playEffect(int note,int key_pressure,int channel_vol,int instrument,int channel) throws java.lang.IllegalStateException, java.lang.IllegalArgumentException
	{
		Mobile.log(Mobile.LOG_INFO, "com.motorola.midi.MidiPlayer is a stub");
	}
}
