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
package org.recompile.mobile;

import java.lang.ref.WeakReference;

import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.Queue;
import java.util.WeakHashMap;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Canvas;
import javax.microedition.m3g.Image2D;
import javax.microedition.m3g.Object3D;
import javax.microedition.media.Manager;
import javax.microedition.midlet.MIDlet;

import com.mascotcapsule.micro3d.v3.Figure;
import com.mascotcapsule.micro3d.v3.Texture;

import org.recompile.freej2me.Config;

/*

	Mobile

	Provides MobilePlatform access to mobile app

*/

public class Mobile
{
	private static MobilePlatform platform;

	// Logging
	public static File logFile;
	private static BufferedWriter logWriter;
	private static final Queue<Runnable> pendingLogs = new LinkedList<Runnable>();

	// MIDlet object memory viewer
	public static final int DBG_REF_LIMIT = 512;
	public static final ArrayList<WeakReference<PlatformImage>> memImages = new ArrayList<WeakReference<PlatformImage>>();
	public static final ArrayList<WeakReference<Image2D>> memM3GImages = new ArrayList<WeakReference<Image2D>>();
	public static final ArrayList<WeakReference<Texture>> memMCv3Images = new ArrayList<WeakReference<Texture>>();
	public static final ArrayList<WeakReference<Object3D>> memM3GObjects = new ArrayList<WeakReference<Object3D>>();
	public static final ArrayList<WeakReference<Figure>> memMCv3Objects = new ArrayList<WeakReference<Figure>>();
	public static final ArrayList<WeakReference<PlatformPlayer>> memPlayers = new ArrayList<WeakReference<PlatformPlayer>>();
	public static final ArrayList<WeakReference<Class<?>>> memClasses = new ArrayList<WeakReference<Class<?>>>();
	public static final WeakHashMap<Class<?>, Long> memClassSizes = new WeakHashMap<Class<?>, Long>();

	public static final String[] supportedEncodings = new String[] {"ISO_8859_1", "Shift_JIS", "EUC_KR"};
	public static final byte ISO_8859_1 = 0;
	public static final byte SHIFT_JIS  = 1;
	public static final byte EUC_KR     = 2;
	// Default MIDP encoding, will be changed by DoJa and any other implementation that use a different encoding
	public static String textEncoding = supportedEncodings[ISO_8859_1];

	private static Display display;

	// Used mostly for pause/resume requests
	public static MIDlet midlet;
	public static String[] scratchPadSizes;

	public static boolean isDoJa = false;
	public static boolean isKDDI = false;
	public static boolean isSKT = false;

	// These flags are used for general compatibility adjustments within FreeJ2ME
	public static int DoJaVersion = 200; // Default DoJa to "Star 2.0" (values are 10, 20, 30, 35, 40, etc for doja x.x, and multiples of 100 are Star)
	public static boolean usingMessagingAPI = false;

	// Whether this instance is allowed to connect to the internet. J2ME is a
	// long-discontinued platform, so apps that do connect to the internet have
	// an inherent risk to them, hence this is disabled by default.
	public static boolean enableNetworking = false;

	// Mobile should contain flags to any and all "speedhacks" present in FreeJ2ME
	public static boolean noAlphaOnBlankImages = false;
	public static boolean noPCMUpsampling = false;

	// MCv3 menu specifics
	public static boolean halfResMCV3Raster = false;
	public static boolean MCV3NoLighting = false;
	public static boolean MCV3PerspectiveCorrection = true;

	// M3G menu specifics
	public static boolean halfResM3GRaster = false;
	public static int m3gAntiAliasingMode = 1;
	public static int m3gBilinearFilterMode = 1;
	public static int m3gDitheringMode = 1;
	public static int m3gPerspectiveCorrectionMode = 1;
	public static int m3gPerspCorrSubFactor = 7;
	public static boolean m3gDisableFog = false;
	public static int m3gMipmapMode = 1;


	// Config file handle
	public static Config config;

	public static int lcdWidth = 240;
	public static int lcdHeight = 320;

	public static String netplayDeviceName = "FreeJ2ME-Plus";
	public static String netPlayCMD = null; // Set when restarting to connect to another player

	// Whether the app has started, so we can run the event thread.
	public static volatile boolean startAppPending = false;

	// Display rotation in degrees.
	public static int rotateDisplay = 0;

	// Support for loading custom MIDI soundfonts
	public static boolean useCustomMidi = false;

	// Maximum amount of exclusive synths. Mainly useful for SMAF/MLD. MIDP can use just 1 or 2.
	public static byte numExclusiveSynths = 4;

	// Support for loading custom text fonts
	public static boolean useCustomTextFont = false;
	public static byte fontSizeOffset = 0; // Size offset to tweak font sizing

	// Enable/Disable audio dumping
	public static boolean dumpAudioStreams = false;

	// Enable/Disable graphics data dumping (unused for now)
	public static boolean dumpGraphicsObjects = false;

	// Enable/disable logging to the console and optionally to a file
	private static final String LOG_FILE = "freej2me_system" + File.separatorChar + "FreeJ2ME.log";
	public static final String SIEMENS_DATA_PATH = "freej2me_system" + File.separatorChar + "SiemensData" + File.separatorChar;
	public static final String XCE_DATA_PATH = "freej2me_system" + File.separatorChar + "XceData" + File.separatorChar;
	public static byte minLogLevel = 2;

	// Log Levels
	public static final byte LOG_NONE    = 0;
	public static final byte LOG_DEBUG   = 1;
	public static final byte LOG_INFO    = 2;
	public static final byte LOG_WARNING = 3;
	public static final byte LOG_ERROR   = 4;
	public static final byte LOG_FATAL   = 5;

	// KDDI/KJX variables
	public static final String tempKJXDir = "." + File.separatorChar + "FreeJ2MEDumps" + File.separatorChar + "KDDI" + File.separatorChar;
	public static boolean deleteTemporaryKJXFiles = true;

	//LCDUI colors
	public static int lcduiBGColor = 0xFFFFFF;
	public static int lcduiStrokeColor = 0x777777;
	public static int lcduiTextColor = 0x000000;

	// Mask for simulating device backlights of early nokias, etc. Used by Display's flashBacklight for example
									  // Disabled  , Green     , Cyan      , Orange    , Violet    , Red       , FunLights (can change)
	public static int[] lcdMaskColors = {0xFFFFFFFF, 0xFF77EF5A, 0xFF5676F6, 0xFFEE9930, 0xFFC47AFF, 0xFFFF6262, 0xFFFFFFFF};
	public static int maskIndex = 1;
	public static boolean renderLCDMask = false;

	// Moto Funlight Regions (here, corners of the screen, Display region is handled through the LCD mask)
	public static boolean funLightsEnabled = false;
	public static int[] funLightRegionColor =
	{
		0x88FFFFFE, // Blank Region color, not used
		0x88FFFFFE, // Display Region color, not used (handled by lcdMaskColors above)
		0x88FFFFFE, // Navigation Key Region
		0x88FFFFFE, // Numeric Keypad Region
		0x88FFFFFE, // Sidebands Region
	};
	public static byte funLightRegionSize = 8;

	// Compatibility settings
	public static boolean compatFantasyZoneFix           = false;
	public static boolean compatTranslateToOriginOnReset = false;
	public static boolean compatImmediateRepaints        = false;
	public static boolean compatRepaintOnSetCurrent      = false;
	public static boolean compatOverridePlatformChecks   = true;
	public static boolean compatSiemensFriendlyDrawing   = false;
	public static boolean compatIgnoreVolumeChanges      = false;
	public static boolean compatMCV3HorizontalFovFix     = false;
	public static boolean compatDoNotTranslateDrawRGB    = false;
	public static boolean compatNightBikeFix             = false;
	public static boolean compatMakeFieldsVolatile       = true;
	public static boolean compatUnsyncMethods            = false;

	// M3G Debug Rendering settings
	public static boolean M3GRenderUntexturedPolygons = false;
	public static boolean M3GRenderWireframe = false;

	// MascotCapsuleV3 Debug Rendering settings
	public static boolean MCV3ShowTimeMetrics = false;
	public static boolean MCV3ShowHeapUsage = false;

	/*
	 * For AWTGUI, the input array is as follows:    [LeftSoft, RightSoft, Up, Left, Fire, Right, Down, 1, 2, 3, 4, 5, 6, 7, 8, 9, *, 0, #, CLR, Fast-Forward, Screenshot, Pause/Resume, BG/FG]
	 * While on Libretro, it's:                      [Up, Down, Left, Right, 9, 7, 0, Fire, RightSoft, LeftSoft, 1,  3,  *,  #,  2,  4,  6,  8,  5, CLR] // Fast-Forward, pause/resume, and screenshot are frontend-governed. BG/FG is not supported because we are out of gamepad keys
	 * private static final int[] libretroKeycodes = {0,  1,    2,     3,    4, 5, 6,  7,     8,          9,     10, 11, 12, 13, 14, 15, 16, 17, 18, 19}; // Doesn't need to be explicitly defined, it's the default array
	 */
	private static final int[] awtguiKeycodes      = {9,  8,    0,     2,    7, 3, 1, 10,    14,         11,     15, 18, 16,  5, 17,  4, 12,  6, 13, 19, 20, 21, 22, 23, 24};
	private static final String[] keyArray = {"Up", "Down", "Left", "Right", "9", "7", "0", "Fire", "RightSoft", "LeftSoft", "1", "3", "*", "#", "2", "4", "6", "8", "5", "CLR", "Fast Forward", "Screenshot", "MIDlet Pause/Resume", "MIDlet FG/BG", "Next Frame"};

	// Key constants for addressing the vendor keycode matrix below. Mostly here
	// to improve readability compared to just hardcoding indices in getMobileKey() and others.
	public static final byte KEY_UP    = 0;
	public static final byte KEY_DOWN  = 1;
	public static final byte KEY_LEFT  = 2;
	public static final byte KEY_RIGHT = 3;
	public static final byte KEY_9     = 4;
	public static final byte KEY_7     = 5;
	public static final byte KEY_0     = 6;
	public static final byte KEY_FIRE  = 7;
	public static final byte KEY_SOFT2 = 8;
	public static final byte KEY_SOFT1 = 9;
	public static final byte KEY_1     = 10;
	public static final byte KEY_3     = 11;
	public static final byte KEY_STAR  = 12;
	public static final byte KEY_POUND = 13;
	public static final byte KEY_2     = 14;
	public static final byte KEY_4     = 15;
	public static final byte KEY_6     = 16;
	public static final byte KEY_8     = 17;
	public static final byte KEY_5     = 18;
	public static final byte KEY_CLR   = 19;
	public static final byte KEY_AMOUNT = 20; // Amount of keys each layout has.

	// Vendor-specific keycode overrides. These follow the libretro indexing (up, down, left, right...)
	private static final int[][] vendorKeycodes =
	{
		// Nokia/Sony Ericsson/Default
		{
			-1, -2, -3, -4, Canvas.KEY_NUM9, Canvas.KEY_NUM7, Canvas.KEY_NUM0,
			-5, -7, -6, Canvas.KEY_NUM1, Canvas.KEY_NUM3, Canvas.KEY_STAR, Canvas.KEY_POUND, Canvas.KEY_NUM2, Canvas.KEY_NUM4,
			Canvas.KEY_NUM6, Canvas.KEY_NUM8, Canvas.KEY_NUM5, Canvas.KEY_CLR,
		},
		// Blackberry 8220, 8520, 8800, 8900, 9000, 9500 keycodes
		{
			1, 6, 2, 5, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			100, 112, 113, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, -88,
		},
		// KDDI
		{
			1, 6, 2, 5, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			8, 21, 20, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// LG
		{
			-1, -2, -3, -4, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			-5, -203, -202, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, -204,
		},
		// Motorola E1000/Alcatel/Softbank
		{
			-1, -6, -2, -5, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			-20, -22, -21, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// Motorola Triplets
		{
			1, 6, 2, 5, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			20, 22, 21, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// Motorola V8
		{
			-1, -2, -3, -4, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			-5, -22, -21, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// Motorola A1000
		{
			-1, -2, -3, -4, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			13, -11, -10, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// Motorola iDEN
		{
			-1, -6, -2, -5, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			-23, -22, -21, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// Nokia Keyboard
		{
			-1, -2, -3, -4, 110, 118, 109,
			-5, -7, -6, 114, 121, 117, 106, 116, 102,
			104, 98, 103, 8,
		},
		// Sagem
		{
			-1, -2, -3, -4, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			-5, -6, -7, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// Siemens
		{
			-59, -60, -61, -62, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			-26, -4, -1, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 8,
		},
		// SKT
		{
			Canvas.KEY_UP, Canvas.KEY_DOWN, Canvas.KEY_LEFT, Canvas.KEY_RIGHT, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Canvas.KEY_FIRE, Canvas.KEY_COMR, Canvas.KEY_COML, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
			Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Canvas.KEY_CLR,
		}
	};

	// FreeJ2ME-Plus starts with the default Nokia/SE layout.
	private static int currentKeylayout = 0;

	// Set whether audio should be enabled or not. Can work around jars that crash FreeJ2ME due to audio
	public static boolean sound = true;

	// Support for explicit FPS limit on jars that require it to work properly
	public static int limitFPS = 60;

	// First ever real hack in FreeJ2ME. Tries to unlock the framerate based on agressiveness
	// 0 = disabled
	// 1 = safe (overrides only Thread.sleep() calls around a flush/paint call)
	// 2 = extended (overrides any and all Thread.sleep() calls)
	// 3 = aggressive (also overrides System.currentTimeMillis and NanoTime)
	public static byte unlockFramerateHack = 0;

	// Libretro flags
	public static boolean isFastForwarding = false;
	public static boolean isPaused = false;
	public static boolean advanceFrame = false;
	public static boolean isHidden = false;
	public static volatile float fastForwardMultiplier = 20.0f;
	public static byte libretroRestartRequested = 0; // Set when FreeJ2ME has to be restarted in some way (often to change character encoding)
	public static byte libretroEncodingRequested = 0; // Encoding FreeJ2ME requested to be re-opened with (check the restartApp() method below)

	// Vodafone has a use for this, but maybe this can be made into an actual viewport AA toggle
	public static boolean isAAEnabled = false;

	// Vibration support for Libretro
	public static int vibrationDuration = 0;
	public static int vibrationStrength = 0xFFFF;

	public static MobilePlatform getPlatform() { return platform; }

	public static void setPlatform(MobilePlatform p, Runnable r)
	{
		platform = p;

		config = new Config();
		config.onChange = r;
	}

	public static Display getDisplay() { return display; }

	public static void setDisplay(Display d) { display = d; }

	public static void setStartAppPending(boolean pending)
	{
		startAppPending = pending;
		if (!pending && display != null) { display.wakeEventThread(); }
	}

	public static InputStream getResourceAsStream(Class c, String resource)
	{
		InputStream stream = platform.loader.getMIDletResourceAsStream(resource);
		return stream == null ? stream : new DataInputStream(stream);
	}

	public static InputStream getMIDletResourceAsStream(String resource)
	{
		InputStream stream = platform.loader.getMIDletResourceAsStream(resource);
		return stream == null ? stream : new DataInputStream(stream);
	}

	public static byte[] getMIDletResourceAsByteArray(String resource)
	{
		return platform.loader.getMIDletResourceAsByteArray(resource);
	}

	public static final int convertAWTKeycode(int keycode)
	{
		return awtguiKeycodes[keycode]; // Cast the received awt key to the correct value.
	}

	public static final int getMobileKey(int keycode)
	{
		if (keycode < 0 || keycode >= KEY_AMOUNT) { return 0; }
		
		int keyval = vendorKeycodes[currentKeylayout][keycode];

		// If we get a MIN_VALUE from the get go, it is probably due to the
		// vendor in question not overriding a given key (most of them use the
		// default numpad values), so in this case, get the keycode from the
		// default mapping which is the one that maps against Canvas directly
		// and is also our default starting layout to begin with.
		if(keyval == Integer.MIN_VALUE) { keyval = vendorKeycodes[0][keycode]; }
		
		// Is keyval still MIN_VALUE? If so, that means we do not have a matching
		// keycode, return 0 like Canvas expects in such scenarios.
		return (keyval == Integer.MIN_VALUE ? 0 : keyval);
	}

	// This is just for a vendor-independent handling of Canvas.getGameAction()
	public static final int getGameAction(int keycode)
	{
		int gameAction = 0;

		for (; gameAction < KEY_AMOUNT; gameAction++)
		{
			if (vendorKeycodes[currentKeylayout][gameAction] == keycode)
			{
				break; // We found a matching key value for the current vendor!
			}
		}

		// Vendor doesn't have a mapping for the key? Could very well be a
		// numpad one, which isn't mapped on them but is on the default mapping.
		if (gameAction == KEY_AMOUNT)
		{
			for (int key = 0; key < KEY_AMOUNT; key++)
			{
				if (vendorKeycodes[0][key] == keycode) { gameAction = key; break; }
			}
		}

		// Does the resulting key map to a game action though?
		switch (gameAction)
		{
			case KEY_UP:    return Canvas.UP;
			case KEY_DOWN:  return Canvas.DOWN;
			case KEY_LEFT:  return Canvas.LEFT;
			case KEY_RIGHT: return Canvas.RIGHT;
			case KEY_2:     return Canvas.UP;
			case KEY_8:     return Canvas.DOWN;
			case KEY_4:     return Canvas.LEFT;
			case KEY_6:     return Canvas.RIGHT;
			case KEY_9:     return Canvas.GAME_D;
			case KEY_7:     return Canvas.GAME_C;
			case KEY_5:     return Canvas.FIRE;
			case KEY_1:     return Canvas.GAME_A;
			case KEY_3:     return Canvas.GAME_B;
			case KEY_0:     return Canvas.KEY_NUM0;
			case KEY_STAR:  return Canvas.KEY_STAR;
			case KEY_POUND: return Canvas.KEY_POUND;
			case KEY_FIRE:  return Canvas.FIRE;
		}

		// If a matching key wasn't found, return 0.
		return 0;
	}

	// The difference between this and getGameAction is that the num keys and
	// arrow keys are separated here, and soft keys are allowed. Why? LCDUI
	// needs softkeys for its Command Bar while TextBox and TextField use
	// arrow keys to write text (arcade-like system) whereas the numpad allows
	// navigation in and out of them since those fields steal the arrows' focus.
	public static final int getCanvasAction(int keycode)
	{
		int gameAction = 0;

		for (; gameAction < KEY_AMOUNT; gameAction++)
		{
			if (vendorKeycodes[currentKeylayout][gameAction] == keycode)
			{
				break; // We found a matching key value for the current vendor!
			}
		}

		// Vendor doesn't have a mapping for the key? Could very well be a
		// numpad one, which isn't mapped on them but is on the default mapping.
		if (gameAction == KEY_AMOUNT)
		{
			for (int key = 0; key < KEY_AMOUNT; key++)
			{
				if (vendorKeycodes[0][key] == keycode) { gameAction = key; break; }
			}
		}
		
		switch (gameAction)
		{
			case KEY_UP:    return Canvas.UP;
			case KEY_DOWN:  return Canvas.DOWN;
			case KEY_LEFT:  return Canvas.LEFT;
			case KEY_RIGHT: return Canvas.RIGHT;
			case KEY_2:     return Canvas.KEY_NUM2;
			case KEY_8:     return Canvas.KEY_NUM8;
			case KEY_4:     return Canvas.KEY_NUM4;
			case KEY_6:     return Canvas.KEY_NUM6;
			case KEY_9:     return Canvas.KEY_NUM9;
			case KEY_7:     return Canvas.KEY_NUM7;
			case KEY_5:     return Canvas.KEY_NUM5;
			case KEY_1:     return Canvas.KEY_NUM1;
			case KEY_3:     return Canvas.KEY_NUM3;
			case KEY_0:     return Canvas.KEY_NUM0;
			case KEY_STAR:  return Canvas.KEY_STAR;
			case KEY_POUND: return Canvas.KEY_POUND;
			case KEY_FIRE:  return Canvas.FIRE;
			case KEY_SOFT1: return Canvas.KEY_SOFT_LEFT;
			case KEY_SOFT2: return Canvas.KEY_SOFT_RIGHT;
		}

		// If a matching key wasn't found, return 0.
		return 0;
	}

	public static final void log(final byte logLevel, final String text)
	{
		if(logLevel == 0 || logLevel < minLogLevel || MobilePlatform.appTerminated) { return; }

		synchronized (pendingLogs)
		{
			pendingLogs.add(new Runnable()
			{
				public void run()
				{
					String logText = "";
					switch(logLevel)
					{
						case LOG_DEBUG:
							logText = new String("[DEBUG] " + text);
							break;
						case LOG_INFO:
							logText = new String("[INFO] " + text);
							break;
						case LOG_WARNING:
							logText = new String("[WARNING] " + text);
							break;
						case LOG_ERROR:
							logText = new String("[ERROR] " + text);
							break;
						case LOG_FATAL:
							logText = new String("[FATAL] " + text);
							break;
					}

					// Log to console only if not libretro, as it won't be seen there anyway
					if(!MobilePlatform.isLibretro) { System.out.println(logText); }

					try
					{
						logWriter.write(logText);
						logWriter.newLine();
						logWriter.flush();
					} catch (IOException e) { System.out.println("Couldn't write to log file: " + e.getMessage()); e.printStackTrace(); }
				}
			});
			pendingLogs.notify();
		}
	}

	/* Clears old log file at boot. */
	public static final void clearOldLog()
	{
		logFile = new File(LOG_FILE);
        if (logFile.exists()) { logFile.delete(); }
		// Create system dir if not available yet and try writing to the log file
		logFile.getParentFile().mkdirs();
		try { logWriter = new BufferedWriter(new FileWriter(logFile, true)); } // This one doesn't need to be closed, it dies with FreeJ2ME-Plus
		catch(IOException e) { System.out.println("Failed to preparate file writer: " + e.getMessage()); e.printStackTrace(); }

		new Thread(new Runnable()
		{
			public void run() { processLogs(); }
		}, "Logging-Thread").start();
	}

	private static final void processLogs()
	{
		Runnable call = null;
		while(true)
		{
			synchronized (pendingLogs)
			{
				while(pendingLogs.isEmpty()) // If we have no serial events to process, and no current displayable change, wait.
				{
					try { pendingLogs.wait(); }
					catch (Exception e) { }
				}

				call = pendingLogs.poll();
				if(call != null) { call.run(); }
			}
		}
	}

	public static boolean updateSettings()
	{
		// Start with system settings
		minLogLevel = (byte) Integer.parseInt(config.sysSettings.get("logLevel"));

		String showFPS = config.sysSettings.get("fpsCounterPosition");
		platform.setShowFPS(showFPS);

		M3GRenderUntexturedPolygons = config.sysSettings.get("M3GUntextured").equals("on");

		M3GRenderWireframe = config.sysSettings.get("M3GWireframe").equals("on");

		MCV3ShowHeapUsage = config.sysSettings.get("MCV3ShowHeapUsage").equals("on");

		MCV3ShowTimeMetrics = config.sysSettings.get("MCV3ShowTimeMetrics").equals("on");

		deleteTemporaryKJXFiles = config.sysSettings.get("deleteTempKJXFiles").equals("on");

		dumpAudioStreams = config.sysSettings.get("dumpAudioStreams").equals("on");

		dumpGraphicsObjects = config.sysSettings.get("dumpGraphicsObjects").equals("on");

		sound = config.sysSettings.get("sound").equals("on");

		enableNetworking = config.sysSettings.get("networking").equals("on");

		String midiSoundfont = config.sysSettings.get("soundfont");
		if(midiSoundfont.equals("Custom") && useCustomMidi == false)      { useCustomMidi = true;  Manager.changeCustomMidi(); }
		else if(midiSoundfont.equals("Default") && useCustomMidi == true) { useCustomMidi = false; Manager.changeCustomMidi(); }

		numExclusiveSynths = (byte) Integer.parseInt(config.sysSettings.get("numsynths"));

		String textFont = config.sysSettings.get("textfont");
		if(textFont.equals("Custom"))       { useCustomTextFont = true; }
		else if(textFont.equals("Default")) { useCustomTextFont = false; }

		netplayDeviceName = config.sysSettings.get("netplayDeviceName");

		// Then move on to per-app settings
		lcdWidth = Integer.parseInt(config.settings.get("scrwidth"));
		lcdHeight = Integer.parseInt(config.settings.get("scrheight"));

		limitFPS = Integer.parseInt(config.settings.get("fps"));
		if(limitFPS > 0) { getPlatform().requiredFrametime = 1000000000 / limitFPS;}

		String phone = config.settings.get("phone");
		currentKeylayout = 0;
		if(phone.equals("BlackBerry89"))  { currentKeylayout = 1; }
		if(phone.equals("KDDI"))          { currentKeylayout = 2; }
		if(phone.equals("LG"))            { currentKeylayout = 3; }
		if(phone.equals("Motorola"))      { currentKeylayout = 4; }
		if(phone.equals("MotoTriplets"))  { currentKeylayout = 5; }
		if(phone.equals("MotoV8"))        { currentKeylayout = 6; }
		if(phone.equals("MotoA1000"))     { currentKeylayout = 7; }
		if(phone.equals("MotoiDEN"))      { currentKeylayout = 8; }
		if(phone.equals("NokiaKeyboard")) { currentKeylayout = 9; }
		if(phone.equals("Sagem"))         { currentKeylayout = 10; }
		if(phone.equals("Siemens"))       { currentKeylayout = 11; }
		if(phone.equals("SKT"))           { currentKeylayout = 12; }

		String lcdBacklightColor = config.settings.get("backlightcolor");
		if(lcdBacklightColor.equals("Disabled"))    { maskIndex = 0; }
		else if(lcdBacklightColor.equals("Green"))  { maskIndex = 1; }
		else if(lcdBacklightColor.equals("Cyan"))   { maskIndex = 2; }
		else if(lcdBacklightColor.equals("Orange")) { maskIndex = 3; }
		else if(lcdBacklightColor.equals("Violet")) { maskIndex = 4; }
		else if(lcdBacklightColor.equals("Red"))    { maskIndex = 5; }

		String dojaString = config.settings.get("dojaversion");
		DoJaVersion = Integer.parseInt(dojaString);

		// Speedhacks
		String speedHackNoAlpha = config.settings.get("spdhacknoalpha");
		if(speedHackNoAlpha.equals("on"))        { noAlphaOnBlankImages = true; }
		else if (speedHackNoAlpha.equals("off")) { noAlphaOnBlankImages = false; }


		String speedHackNoPCMUpsample = config.settings.get("spdhacknopcmupsample");
		if(speedHackNoPCMUpsample.equals("on"))        { noPCMUpsampling = true; }
		else if (speedHackNoPCMUpsample.equals("off")) { noPCMUpsampling = false; }

		// MCv3 Menu
		String speedHackMCV3HalfRes = config.settings.get("spdhackmcv3halfres");
		if(speedHackMCV3HalfRes.equals("on"))        { halfResMCV3Raster = true; }
		else if (speedHackMCV3HalfRes.equals("off")) { halfResMCV3Raster = false; }

		String speedHackMCV3NoLighting = config.settings.get("spdhackmcv3nolighting");
		if(speedHackMCV3NoLighting.equals("on"))        { MCV3NoLighting = true; }
		else if (speedHackMCV3NoLighting.equals("off")) { MCV3NoLighting = false; }

		String MCv3PCorr = config.settings.get("mcv3perspcorrmode");
		if(MCv3PCorr.equals("on"))        { MCV3PerspectiveCorrection = true; }
		else if (MCv3PCorr.equals("off")) { MCV3PerspectiveCorrection = false; }

		// M3G Menu
		String speedHackM3GHalfRes = config.settings.get("spdhackm3ghalfres");
		if(speedHackM3GHalfRes.equals("on"))        { halfResM3GRaster = true; }
		else if (speedHackM3GHalfRes.equals("off")) { halfResM3GRaster = false; }

		String m3gantialias = config.settings.get("m3gantialiasmode");
		if(m3gantialias.equals("on"))        { m3gAntiAliasingMode = 2; }
		else if(m3gantialias.equals("app"))  { m3gAntiAliasingMode = 1; }
		else if (m3gantialias.equals("off")) { m3gAntiAliasingMode = 0; }

		String m3gbilinear = config.settings.get("m3gbilinearmode");
		if(m3gbilinear.equals("on"))        { m3gBilinearFilterMode = 2; }
		else if(m3gbilinear.equals("app"))  { m3gBilinearFilterMode = 1; }
		else if (m3gbilinear.equals("off")) { m3gBilinearFilterMode = 0; }

		String m3gdithering = config.settings.get("m3gditheringmode");
		if(m3gdithering.equals("on"))        { m3gDitheringMode = 2; }
		else if(m3gdithering.equals("app"))  { m3gDitheringMode = 1; }
		else if (m3gdithering.equals("off")) { m3gDitheringMode = 0; }

		String m3gperspcorr = config.settings.get("m3gperspcorrmode");
		if(m3gperspcorr.equals("on"))        { m3gPerspectiveCorrectionMode = 2; }
		else if(m3gperspcorr.equals("app"))  { m3gPerspectiveCorrectionMode = 1; }
		else if (m3gperspcorr.equals("off")) { m3gPerspectiveCorrectionMode = 0; }

		String m3gperspcorrfact = config.settings.get("m3gperspcorrsubfactor");
		if(m3gperspcorrfact.equals("extra"))        { m3gPerspCorrSubFactor = 3; }
		else if(m3gperspcorrfact.equals("high"))    { m3gPerspCorrSubFactor = 7; }
		else if (m3gperspcorrfact.equals("medium")) { m3gPerspCorrSubFactor = 15; }
		else if (m3gperspcorrfact.equals("low"))    { m3gPerspCorrSubFactor = 31; }

		String m3gfog = config.settings.get("m3gdisablefog");
		if(m3gfog.equals("on"))        { m3gDisableFog = true; }
		else if (m3gfog.equals("off")) { m3gDisableFog = false; }

		String m3gmipmap = config.settings.get("m3gmipmapmode");
		if(m3gmipmap.equals("linear"))    { m3gMipmapMode = 3; }
		if(m3gmipmap.equals("nearest"))   { m3gMipmapMode = 2; }
		else if(m3gmipmap.equals("app"))  { m3gMipmapMode = 1; }
		else if (m3gmipmap.equals("off")) { m3gMipmapMode = 0; }

		// Compatibility settings (this will probably expand in the future)
		String fantasyZoneFix = config.settings.get("compatfantasyzonefix");
		if(fantasyZoneFix.equals("on"))        { compatFantasyZoneFix = true; }
		else if (fantasyZoneFix.equals("off")) { compatFantasyZoneFix = false; };

		String translateToOriginOnReset = config.settings.get("compattranstooriginonreset");
		if(translateToOriginOnReset.equals("on"))        { compatTranslateToOriginOnReset = true; }
		else if (translateToOriginOnReset.equals("off")) { compatTranslateToOriginOnReset = false; }

		String immediateRepaints = config.settings.get("compatimmediaterepaints");
		if(immediateRepaints.equals("on"))        { compatImmediateRepaints = true; }
		else if (immediateRepaints.equals("off")) { compatImmediateRepaints = false; }

		String repaintOnSetCur = config.settings.get("compatrepaintonsetcurrent");
		if(repaintOnSetCur.equals("on"))        { compatRepaintOnSetCurrent = true; }
		else if (repaintOnSetCur.equals("off")) { compatRepaintOnSetCurrent = false; }

		String overridePlatChecks = config.settings.get("compatoverrideplatchecks");
		if(overridePlatChecks.equals("on"))        { compatOverridePlatformChecks = true; }
		else if (overridePlatChecks.equals("off")) { compatOverridePlatformChecks = false; }

		String siemensFriendlyDrawing = config.settings.get("compatsiemensfriendlydrawing");
		if(siemensFriendlyDrawing.equals("on"))        { compatSiemensFriendlyDrawing = true; }
		else if (siemensFriendlyDrawing.equals("off")) { compatSiemensFriendlyDrawing = false; }

		String ignoreVolumeChanges = config.settings.get("compatignorevolumechanges");
		if(ignoreVolumeChanges.equals("on"))        { compatIgnoreVolumeChanges = true; }
		else if (ignoreVolumeChanges.equals("off")) { compatIgnoreVolumeChanges = false; }

		String MCV3HorizFovFix = config.settings.get("compatmcv3horizfovfix");
		if(MCV3HorizFovFix.equals("on"))        { compatMCV3HorizontalFovFix = true; }
		else if (MCV3HorizFovFix.equals("off")) { compatMCV3HorizontalFovFix = false; }

		String noTranslateDrawRGB = config.settings.get("compatnotranslatedrawrgb");
		if(noTranslateDrawRGB.equals("on"))        { compatDoNotTranslateDrawRGB = true; }
		else if (noTranslateDrawRGB.equals("off")) { compatDoNotTranslateDrawRGB = false; }

		String NightBikeFix = config.settings.get("compatNightBikeFix");
		if(NightBikeFix.equals("on"))        { compatNightBikeFix = true; }
		else if (NightBikeFix.equals("off")) { compatNightBikeFix = false; }

		String makeFieldsVolatile = config.settings.get("compatMakeFieldsVolatile");
		if(makeFieldsVolatile.equals("on"))        { compatMakeFieldsVolatile = true; }
		else if (makeFieldsVolatile.equals("off")) { compatMakeFieldsVolatile = false; }

		String unsyncMethods = config.settings.get("compatUnsyncMethods");
		if(unsyncMethods.equals("on"))        { compatUnsyncMethods = true; }
		else if (unsyncMethods.equals("off")) { compatUnsyncMethods = false; }
		
		// Other settings
		String fontOffset = config.settings.get("fontoffset");
		fontSizeOffset = (byte) Integer.parseInt(fontOffset);

		org.recompile.mobile.PlatformFont.updateDefaultFont();

		String fpsHackSetting = config.settings.get("fpshack");
		if(fpsHackSetting.equals("Disabled"))        { unlockFramerateHack = 0; }
		else if(fpsHackSetting.equals("Safe"))       { unlockFramerateHack = 1; }
		else if(fpsHackSetting.equals("Extended"))   { unlockFramerateHack = 2; }
		else if(fpsHackSetting.equals("Aggressive")) { unlockFramerateHack = 3; }

		// Rotation is left at the end since it governs this method's return value
		String rotate = config.settings.get("rotate");

		// Compat for older rotation scheme
		if(rotate.equals("on"))  { rotate = "270"; }
		if(rotate.equals("off")) { rotate = "0"; }

		if(Integer.parseInt(rotate) != rotateDisplay)
		{
			rotateDisplay = Integer.parseInt(rotate);
			return true;
		}
		// If no rotation has to be done, return false
		return false;
	}

	public static void restartApp()
	{
		try
		{
			String java = System.getProperty("java.home") + "/bin/java";
			String classPath = System.getProperty("java.class.path");

			// Get the main class name
			String mainClass = getMainClassFromJar("file:" + classPath);

			String jarPath = null;

			if(MobilePlatform.fileName != null)
			{
				File jarFile = new File(platform.fileName.replace("file:", "").trim());
				jarPath = jarFile.getCanonicalPath();
			}

			if(!MobilePlatform.isLibretro)
			{
				String[] commands = netPlayCMD != null ? new String[] { java, "-jar", "-Dfile.encoding="+textEncoding, classPath, jarPath, netPlayCMD}
					: new String[] { java, "-jar", "-Dfile.encoding="+textEncoding, classPath, jarPath};

				ProcessBuilder processBuilder = null;

				if(jarPath != null) { processBuilder = new ProcessBuilder(commands); }
				else
				{ 
					processBuilder = new ProcessBuilder(netPlayCMD != null ? new String[] { java, "-jar", "-Dfile.encoding="+textEncoding, classPath, netPlayCMD}
						: new String[] { java, "-jar", "-Dfile.encoding="+textEncoding, classPath});
				}

				processBuilder.start();

				System.exit(0);
			}
			else // Libretro governs loading the process up again and not the jar, so post a request for it to do so
			{
				libretroRestartRequested = 1;
				if(textEncoding.equals("ISO_8859_1"))         { libretroEncodingRequested = 0; }
				else if(textEncoding.equals("Shift_JIS"))     { libretroEncodingRequested = 1; }
				else if(textEncoding.equals("EUC_KR"))        { libretroEncodingRequested = 2; }
				// TODO: Support other encodings
			}
		}
		catch(Exception e) { log(Mobile.LOG_INFO, Mobile.class.getName() + ": " + "Failed to restart FreeJ2ME: " + e.getMessage()); e.printStackTrace(); }
	}

	private static String getMainClassFromJar(String classPath)
	{
        try
		{
            URL jarUrl = new URL(classPath);

			JarFile jarFile = new JarFile(jarUrl.getFile());
			Manifest manifest = jarFile.getManifest();
			Attributes attributes = manifest.getMainAttributes();
			return attributes.getValue("Main-Class");
        }
		catch (Exception e) { return null; } // This normally shouldn't fail
    }

	public static void addImageReference(PlatformImage img)
	{
		synchronized(memImages)
		{
			// Clean up any null/weak references
			if(memImages.size() > DBG_REF_LIMIT) { cleanNullRefs(memImages); }
		
			if (img != null)
			{
				memImages.add(new WeakReference<PlatformImage>(img));
			}
		}
	}

	public static void addM3GImageReference(Image2D img)
	{
		synchronized(memM3GImages)
		{
			// Clean up any null/weak references
			if(memM3GImages.size() > DBG_REF_LIMIT) { cleanNullRefs(memM3GImages); }
		
			if (img != null)
			{
				memM3GImages.add(new WeakReference<Image2D>(img));
			}
		}
	}

	public static void addMCv3ImageReference(Texture img)
	{
		synchronized(memMCv3Images)
		{
			// Clean up any null/weak references
			if(memMCv3Images.size() > DBG_REF_LIMIT) { cleanNullRefs(memMCv3Images); }
		
			if (img != null)
			{
				memMCv3Images.add(new WeakReference<Texture>(img));
			}
		}
	}

	public static void addM3GObjectReference(Object3D obj)
	{
		if (obj == null) { return; }
		
		synchronized(memM3GObjects)
		{
			boolean duplicatedRef = false;
			
			// Clean up any null/cleared weak references and check for an existing live reference to obj
			for (int i = 0; i < memM3GObjects.size(); i++)
			{
				WeakReference<Object3D> ref = memM3GObjects.get(i);
				Object3D objRef = (ref != null) ? ref.get() : null;
				if (objRef == null)
				{
					memM3GObjects.remove(i);
					i--;
				}
				else if (objRef == obj) { duplicatedRef = true; }
			}
	
			if (!duplicatedRef) { memM3GObjects.add(new WeakReference<Object3D>(obj)); }
		}
	}

	public static void addMCv3ObjectReference(Figure obj)
	{
		if (obj == null) { return; }
		
		synchronized(memMCv3Objects)
		{
			boolean duplicatedRef = false;
			
			// Clean up any null/cleared weak references and check for an existing live reference to obj
			for (int i = 0; i < memMCv3Objects.size(); i++)
			{
				WeakReference<Figure> ref = memMCv3Objects.get(i);
				Figure objRef = (ref != null) ? ref.get() : null;
				if (objRef == null)
				{
					memMCv3Objects.remove(i);
					i--;
				}
				else if (objRef == obj) { duplicatedRef = true; }
			}
	
			if (!duplicatedRef) { memMCv3Objects.add(new WeakReference<Figure>(obj)); }
		}
	}

	public static void addPlayerReference(PlatformPlayer player)
	{
		synchronized(memPlayers)
		{
			// Clean up any null/weak references
			if(memPlayers.size() > DBG_REF_LIMIT) { cleanNullRefs(memPlayers); }
		
			if (player != null) { memPlayers.add(new WeakReference<PlatformPlayer>(player)); }
		}
	}

	public static void addClassReference(Class<?> cls)
	{
		synchronized(memClasses)
		{
			// Clean up any null/weak references
			if(memClasses.size() > DBG_REF_LIMIT) { cleanNullRefs(memClasses); }
		
			if (cls != null) { memClasses.add(new WeakReference<Class<?>>(cls)); }
		}
	}

	public static void recordClassSize(Class<?> cls, long bytes)
	{
		if (cls == null) { return; }
		synchronized (memClassSizes)
		{
			memClassSizes.put(cls, Long.valueOf(Math.max(0L, bytes)));
		}
	}

	public static long getRecordedClassSize(Class<?> cls)
	{
		if (cls == null) { return 0L; }
		synchronized (memClassSizes)
		{
			Long val = memClassSizes.get(cls);
			return (val != null) ? val.longValue() : 0L;
		}
	}

	public static void cleanNullRefs(ArrayList<? extends WeakReference<?>> memList)
	{
		// If this is going beyond the limit, and largely so, just nuke the list
		// and start again as the app is churning references out without a care for
		// proper J2ME object lifecycle. Having the debug window go out of sync
		// with what the app currently has loaded is better than stalling emulation. 
		if(memList.size() > DBG_REF_LIMIT * 2) { memList.clear(); return; }
		
		for (int i = 0; i < memList.size(); i++)
		{
			WeakReference<?> ref = memList.get(i);
			Object obj = (ref != null) ? ref.get() : null;
			if ((obj == null) || (obj instanceof PlatformPlayer
				&& ((PlatformPlayer) obj).getState() == javax.microedition.media.Player.CLOSED))
			{
				memList.remove(i);
				i--;
			}
		}
	}
}
