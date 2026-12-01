package com.motorola.iden.lcdui;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.Displayable;
import javax.microedition.midlet.MIDlet;

import org.recompile.mobile.Mobile;

public class ExternalDisplay {
	
	public void requestDisplay()
	{
		Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.requestDisplay() is a stub");
	}

	public boolean getFlipState() 
	{
		Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.getFlipState() is a stub");
		return true;
	}

	public static int getHeight() 
	{
		return Mobile.lcdHeight;
	}
   
	public static int getWidth()
	{
		return Mobile.lcdWidth;
	}
  
	public boolean isColor()
	{
		Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.isColor() is a stub");
		return true;
	}
   
	public int numColors()
	{
		Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.numColors() is a stub");
		return 256;
	}

    public void releaseDisplay() 
    {
    	Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.releaseDisplay() is a stub");
    }
    
    public static ExternalDisplay getDisplay(MIDlet m)
    {
    	Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.getDisplay(MIDlet) is a stub");
		return new ExternalDisplay();
    	
    }
    
    public Displayable getCurrent() 
    {
    	Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.getCurrent() is a stub");
    	return null;
    }
    
    public void setCurrent(Alert alert, Displayable nextDisplayable) 
    {
    	Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.setCurrent(Alert, Displayable) is a stub");
    }
  
    
    public void setCurrent(Displayable nextDisplayable) 
    {
    	Mobile.log(Mobile.LOG_INFO, "com.motorola.iden.lcdui.ExternalDisplay.setCurrent(Displayable) is a stub");
    }
  
}
