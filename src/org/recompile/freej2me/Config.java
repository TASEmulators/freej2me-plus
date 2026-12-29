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
package org.recompile.freej2me;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Vector;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UnsupportedEncodingException;

import javax.microedition.rms.RecordStore;

import org.recompile.mobile.Mobile;

public class Config
{
	public boolean isRunning = false;

	private int width;
	private int height;

	private File cFile;
	private String configPath = "";
	private String configFile = "";

	private File sFile;
	private final String systemPath = "freej2me_system/";
	private final String systemFile = systemPath + "freej2me.conf";

	public static int inputKeycodes[] = new int[]
	{
		81,  // Q Key
		87,  // W Key
		38,  // Arrow Up
		37,  // Arrow Left
		10,  // Enter Key
		39,  // Arrow Right
		40,  // Arrow Down
		103, // Numpad_7
		104, // Numpad_8
		105, // Numpad_9
		100, // Numpad_4
		101, // Numpad_5
		102, // Numpad_6
		97,  // Numpad_1
		98,  // Numpad_2
		99,  // Numpad_3
		69,  // E Key
		96,  // Numpad_0
		82,  // R Key
		65,  // A key
		32,  // Space Key (for Standalone fast-forward)
		67,  // C Key (for Standalone screenshots)
		88,  // X Key (for Standalone Pause/Resume)
		90,  // Z Key (for Standalone App BG/FG support)
		78   // N key (For Standalone Frame Advance)
	};

	public static int gamepadKeycodes[] = new int[]
	{
		0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
		0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
	};

	// Gamepad key names are given by the custom gamepad API itself.
	public static String gamepadKeyNames[] = new String[]
	{
		"", "", "", "", "", "", "", "", "", "", "", "", "", "",
		"", "", "", "", "", "", "", "", "", "", ""
	};

	// Array with key names that match to each array index above.
	private static final String[] KEY_NAMES = {
		"input_LeftSoft", "input_RightSoft", "input_ArrowUp", "input_ArrowLeft",
		"input_Fire", "input_ArrowRight", "input_ArrowDown", "input_Num7",
		"input_Num8", "input_Num9", "input_Num4", "input_Num5",
		"input_Num6", "input_Num1", "input_Num2", "input_Num3",
		"input_Star", "input_Num0", "input_Pound", "input_CLR",
		"input_FastForward", "input_Screenshot", "input_PauseResume",
		"input_HideRestore", "input_FrameAdvance"
	};

	public Runnable onChange;

	public HashMap<String, String> settings = new HashMap<String, String>(48);
	public HashMap<String, String> sysSettings = new HashMap<String, String>(16);

	// How many apps File > Open Recent remembers. Does anyone need more than 5?
	// Gonna wait for that, don't want to clutter FJ2ME+'s sys config too much.
	public static final int MAX_RECENT_APPS = 5;

	public final Vector<String> recentApps = new Vector<String>();

	public Config()
	{
		width = Mobile.getPlatform().lcdWidth;
		height = Mobile.getPlatform().lcdHeight;

		onChange = new Runnable() { public void run() {} };
	}

	public void init(String appname)
	{
		// Load Config //
		try
		{
			File configDir = resolveConfigDir(appname);
			configPath = configDir.getPath();
			configFile = new File(configDir, "game.conf").getPath();

			File sysDir = new File(systemPath);
			if (!sysDir.exists()) { sysDir.mkdirs(); }
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, Config.class.getName() + ": " +
				"Problem Creating Config Path (" + configPath + ") :" + e.getMessage());
		}

		// Check Config Files
		try
		{
			cFile = new File(configFile);

			// Load default settings if they do not exist yet
			if(!cFile.exists())
			{
				settings.put("scrwidth", ""+width);
				settings.put("scrheight", ""+height);
				settings.put("phone", "Standard");
				settings.put("backlightcolor", "Disabled");
				settings.put("rotate", "0");
				settings.put("fps", "60");
				settings.put("fontoffset", "0");
				settings.put("spdhacknoalpha", "off");
				settings.put("spdhacknopcmupsample", "off");
				settings.put("compatfantasyzonefix", "off");
				settings.put("compattranstooriginonreset", "off");
				settings.put("compatimmediaterepaints", "off");
				settings.put("compatrepaintonsetcurrent", "off");
				settings.put("compatoverrideplatchecks", "on");
				settings.put("compatsiemensfriendlydrawing", "off");
				settings.put("compatignorevolumechanges", "off");
				settings.put("compatnotranslatedrawrgb", "off");
				settings.put("compatmcv3horizfovfix", "off");
				settings.put("compatNightBikeFix", "off");
				settings.put("compatMakeFieldsVolatile", "on");
				settings.put("compatUnsyncMethods", "off");
				settings.put("fpshack", "Disabled");
				settings.put("spdhackm3ghalfres", "off");
				settings.put("m3gantialiasmode", "app");
				settings.put("m3gbilinearmode", "app");
				settings.put("m3gditheringmode", "app");
				settings.put("m3gperspcorrmode", "app");
				settings.put("m3gmipmapmode", "app");
				settings.put("m3gperspcorrsubfactor", "high");
				settings.put("m3gdisablefog", "off");
				settings.put("spdhackmcv3halfres", "off");
				settings.put("spdhackmcv3nolighting", "off");
				settings.put("mcv3perspcorrmode", "on");
				settings.put("dojaversion", "200");
				saveConfig();
			}
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, Config.class.getName() + ": " + "Problem Opening Config (" + configFile + ") :" + e.getMessage());
		}

		readConfig(cFile, settings);
		cleanAppSettings();
	}

	private void cleanAppSettings()
	{
		settings.remove("compatcliprectongfxreset");
		settings.remove("width");
		settings.remove("height");
		settings.remove("compatignoregccalls");
		settings.remove("compatnonfatalnullimage");
		settings.remove("sound");
		settings.remove("soundfont");
		settings.remove("textfont");
		settings.remove("spdhackm3gdisablebilinear");

		if ("on".equals(settings.get("rotate"))) settings.put("rotate", "270");
		else if ("off".equals(settings.get("rotate"))) settings.put("rotate", "0");

		if ("Sharp".equals(settings.get("phone"))) settings.put("phone", "MotoTriplets");

		if (!settings.containsKey("scrwidth")) { settings.put("scrwidth", "" + Mobile.lcdWidth); }
		if (!settings.containsKey("scrheight")) { settings.put("scrheight", "" + Mobile.lcdHeight); }
		if (!settings.containsKey("phone")) { settings.put("phone", "Standard"); }
		if (!settings.containsKey("backlightcolor")) { settings.put("backlightcolor", "Disabled"); }
		if (!settings.containsKey("rotate")) { settings.put("rotate", "" + Mobile.rotateDisplay); }
		if (!settings.containsKey("fps")) { settings.put("fps", "" + Mobile.limitFPS); }
		if (!settings.containsKey("fontoffset")) { settings.put("fontoffset", "" + Mobile.fontSizeOffset); }
		if (!settings.containsKey("spdhacknoalpha")) { settings.put("spdhacknoalpha", Mobile.noAlphaOnBlankImages ? "on" : "off"); }
		if (!settings.containsKey("spdhacknopcmupsample")) { settings.put("spdhacknopcmupsample", Mobile.noPCMUpsampling ? "on" : "off"); }
		if (!settings.containsKey("compatfantasyzonefix")) { settings.put("compatfantasyzonefix", "off"); }
		if (!settings.containsKey("compattranstooriginonreset")) { settings.put("compattranstooriginonreset", "off"); }
		if (!settings.containsKey("compatimmediaterepaints")) { settings.put("compatimmediaterepaints", "off"); }
		if (!settings.containsKey("compatrepaintonsetcurrent")) { settings.put("compatrepaintonsetcurrent", "off"); }
		if (!settings.containsKey("compatoverrideplatchecks")) { settings.put("compatoverrideplatchecks", "on"); }
		if (!settings.containsKey("compatsiemensfriendlydrawing")) { settings.put("compatsiemensfriendlydrawing", "off"); }
		if (!settings.containsKey("compatignorevolumechanges")) { settings.put("compatignorevolumechanges", "off"); }
		if (!settings.containsKey("compatnotranslatedrawrgb")) { settings.put("compatnotranslatedrawrgb", "off"); }
		if (!settings.containsKey("compatmcv3horizfovfix")) { settings.put("compatmcv3horizfovfix", "off"); }
		if (!settings.containsKey("compatNightBikeFix")) { settings.put("compatNightBikeFix", "off"); }
		if (!settings.containsKey("compatMakeFieldsVolatile")) { settings.put("compatMakeFieldsVolatile", "on"); }
		if (!settings.containsKey("compatUnsyncMethods")) { settings.put("compatUnsyncMethods", "off"); }
		if (!settings.containsKey("fpshack")) { settings.put("fpshack", "Disabled"); }
		if (!settings.containsKey("spdhackm3ghalfres")) { settings.put("spdhackm3ghalfres", "off"); }
		if (!settings.containsKey("m3gantialiasmode")) { settings.put("m3gantialiasmode", "app"); }
		if (!settings.containsKey("m3gbilinearmode")) { settings.put("m3gbilinearmode", "app"); }
		if (!settings.containsKey("m3gditheringmode")) { settings.put("m3gditheringmode", "app"); }
		if (!settings.containsKey("m3gperspcorrmode")) { settings.put("m3gperspcorrmode", "app"); }
		if (!settings.containsKey("m3gmipmapmode")) { settings.put("m3gmipmapmode", "app"); }
		if (!settings.containsKey("m3gperspcorrsubfactor")) { settings.put("m3gperspcorrsubfactor", "high"); }
		if (!settings.containsKey("m3gdisablefog")) { settings.put("m3gdisablefog", "off"); }
		if (!settings.containsKey("spdhackmcv3halfres")) { settings.put("spdhackmcv3halfres", "off"); }
		if (!settings.containsKey("spdhackmcv3nolighting")) { settings.put("spdhackmcv3nolighting", "off"); }
		if (!settings.containsKey("mcv3perspcorrmode")) { settings.put("mcv3perspcorrmode", "on"); }
		if (!settings.containsKey("dojaversion")) { settings.put("dojaversion", "" + Mobile.DoJaVersion); }
	}

	private void cleanSystemSettings()
	{
		if (!sysSettings.containsKey("fpsCounterPosition")) { sysSettings.put("fpsCounterPosition", "Off"); }
		if (!sysSettings.containsKey("logLevel")) { sysSettings.put("logLevel", "2"); }
		if (!sysSettings.containsKey("numsynths")) { sysSettings.put("numsynths", "4"); }
		if (!sysSettings.containsKey("M3GWireframe")) { sysSettings.put("M3GWireframe", "off"); }
		if (!sysSettings.containsKey("M3GUntextured")) { sysSettings.put("M3GUntextured", "off"); }
		if (!sysSettings.containsKey("MCV3ShowTimeMetrics")) { sysSettings.put("MCV3ShowTimeMetrics", "off"); }
		if (!sysSettings.containsKey("MCV3ShowHeapUsage")) { sysSettings.put("MCV3ShowHeapUsage", "off"); }
		if (!sysSettings.containsKey("deleteTempKJXFiles")) { sysSettings.put("deleteTempKJXFiles", "on"); }
		if (!sysSettings.containsKey("dumpAudioStreams")) { sysSettings.put("dumpAudioStreams", "off"); }
		if (!sysSettings.containsKey("dumpGraphicsObjects")) { sysSettings.put("dumpGraphicsObjects", "off"); }
		if (!sysSettings.containsKey("sound")) { sysSettings.put("sound", Mobile.sound ? "on" : "off"); }
		if (!sysSettings.containsKey("soundfont")) { sysSettings.put("soundfont", "Default"); }
		if (!sysSettings.containsKey("textfont")) { sysSettings.put("textfont", Mobile.useCustomTextFont ? "Custom" : "Default"); }
		if (!sysSettings.containsKey("networking")) { sysSettings.put("networking", "off"); }
		if (!sysSettings.containsKey("netplayDeviceName")) { sysSettings.put("netplayDeviceName", "FreeJ2ME-Plus"); }
		if (!sysSettings.containsKey("netplayRendezvous")) { sysSettings.put("netplayRendezvous", ""); }
		if (!sysSettings.containsKey("lang")) { sysSettings.put("lang", "auto"); }

		for (int i = 0; i < KEY_NAMES.length; i++)
		{
			if (!sysSettings.containsKey(KEY_NAMES[i]) || !sysSettings.containsKey("Gamepad"+KEY_NAMES[i]))
			{
				sysSettings.put(KEY_NAMES[i], String.valueOf(inputKeycodes[i]));
				sysSettings.put("Gamepad" + KEY_NAMES[i], String.valueOf(gamepadKeycodes[i] + "_"));
			}
			else
			{
				try
				{
					inputKeycodes[i] = Integer.parseInt(sysSettings.get(KEY_NAMES[i]));
					String[] parts = sysSettings.get("Gamepad"+KEY_NAMES[i]).split("_", 2);
					gamepadKeycodes[i] = Integer.parseInt(parts[0]);
					gamepadKeyNames[i] = parts[1];
				}
				catch (NumberFormatException e) { }
			}
		}
	}

	private void readConfig(File file, HashMap<String, String> targetMap)
	{
		if (!file.exists()) { return; }

		BufferedReader reader = null;
		try
		{
			reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
			String line;
			while ((line = reader.readLine()) != null)
			{
				String[] parts = line.split(":", 2);
				if (parts.length == 2)
				{
					String key = parts[0].trim();
					String val = parts[1].trim();
					if (key.length() != 0 && val.length() != 0)
					{
						targetMap.put(key, val);
					}
				}
			}
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, Config.class.getName() + ": " +
				"Problem Reading Config (" + configFile + ") : " + e.getMessage());
		}
		finally
		{
			if (reader != null)
			{
				try { reader.close(); }
				catch (Exception e) { }
			}
		}
	}

	// We need this in order to read freej2me.conf before a jar is loaded,
	// otherwise there's no way to properly apply Netplay name and UI language.
	public void loadSystemSettings()
	{
		sFile = new File(systemFile);
		if(!sFile.exists())
		{
			sysSettings.put("fpsCounterPosition", "Off");
			sysSettings.put("logLevel", "2");
			sysSettings.put("numsynths", "4");
			sysSettings.put("M3GWireframe", "off");
			sysSettings.put("M3GUntextured", "off");
			sysSettings.put("MCV3ShowTimeMetrics", "off");
			sysSettings.put("MCV3ShowHeapUsage", "off");
			sysSettings.put("deleteTempKJXFiles", "on");
			sysSettings.put("dumpAudioStreams", "off");
			sysSettings.put("dumpGraphicsObjects", "off");
			sysSettings.put("sound", "on");
			sysSettings.put("soundfont", "Default");
			sysSettings.put("textfont", "Default");
			sysSettings.put("networking", "off");
			sysSettings.put("netplayDeviceName", "FreeJ2ME-Plus");
			sysSettings.put("netplayRendezvous", "");
			sysSettings.put("lang", "auto");
			saveSystemConfig();
		}
		readConfig(sFile, sysSettings);
		cleanSystemSettings();

		// The netplay dialog can be opened before a game is even loaded, so
		// update its state right here (other similar sys settings may follow
		// suit).
		Mobile.enableNetworking = "on".equals(sysSettings.get("networking"));

		loadRecentApps();
		// AWT Inputs
		updateAWTInputs();
	}

	public void saveConfig() { saveFile(cFile, settings); }

	private void loadRecentApps()
	{
		for (int i = 0; i < MAX_RECENT_APPS; i++)
		{
			String app = sysSettings.get("recentApp" + i);
			if (app == null) { break; }

			recentApps.addElement(app);
		}
	}

	public void addRecentApp(String path)
	{
		while (recentApps.removeElement(path)) { } // Don't list the same app more than once

		recentApps.insertElementAt(path, 0);
		while (recentApps.size() > MAX_RECENT_APPS) { recentApps.removeElementAt(recentApps.size() - 1); }

		saveRecentApps();
	}

	public void clearRecentApps()
	{
		recentApps.clear();
		saveRecentApps();
	}

	private void saveRecentApps()
	{
		// Some safeguards because a recent app will come here before a jar loads,
		// so the system dir may not exist yet.
		File dir = new File(systemPath);
		if (!dir.exists()) { dir.mkdirs(); }

		for (int i = 0; i < MAX_RECENT_APPS; i++)
		{
			if (i < recentApps.size()) { sysSettings.put("recentApp" + i, recentApps.elementAt(i)); }
			else { sysSettings.remove("recentApp" + i); }
		}

		saveSystemConfig();
	}

	public void saveSystemConfig() { saveFile(sFile, sysSettings); }

	private void saveFile(File file, HashMap<String, String> map)
	{
		if(file == null) { return; }

		List<String> sortedKeys = new ArrayList<String>(map.keySet());
		Collections.sort(sortedKeys);

		BufferedWriter writer = null;
		try
		{
			writer = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(file), "UTF-8"));
			for (String key : sortedKeys)
				{ writer.write(key + ":" + map.get(key) + "\n"); }
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, Config.class.getName() + ": " + "Problem saving (" +
				file.getPath() + ") config: " + e.getMessage());
		}
		finally
		{
			if (writer != null)
			{
				try { writer.close(); }
				catch (Exception e) { }
			}
		}
	}

	public void updateDisplaySize(int w, int h)
	{
		settings.put("scrwidth", ""+w);
		settings.put("scrheight", ""+h);
		saveConfig();
		onChange.run();
		width = w;
		height = h;
	}

	// Per-app settings
	public void updateSetting(String key, String value)
	{
		Mobile.log(Mobile.LOG_DEBUG, Config.class.getName() + ": " + "Config: "+ key + " : " + value);

		settings.put(key, value);
		saveConfig();
		onChange.run();
	}

	// System settings
	public void updateSysSetting(String key, String value)
	{
		Mobile.log(Mobile.LOG_DEBUG, Config.class.getName() + ": " + "SysConfig: "+ key + " : " + value);

		sysSettings.put(key, value);
		saveSystemConfig();
		onChange.run();
	}

	public void updateAWTInputs()
	{
		Mobile.log(Mobile.LOG_DEBUG, Config.class.getName() + ": " + "Updating inputs on System file");

		for (int i = 0; i < KEY_NAMES.length; i++)
		{
			sysSettings.put(KEY_NAMES[i], String.valueOf(inputKeycodes[i]));
			sysSettings.put("Gamepad" + KEY_NAMES[i], String.valueOf(gamepadKeycodes[i]) + "_" + gamepadKeyNames[i]);
		}
		saveSystemConfig();
		onChange.run();
	}
	
	private static File resolveConfigDir(String appname)
	{
		String dataPath = Mobile.getPlatform().dataPath;
		File configRoot = (dataPath == null || dataPath.isEmpty()) ? new File("./config") : new File(dataPath, "config");
		File newDir = new File(configRoot, RecordStore.generateDirName(appname));

		if (newDir.exists() && newDir.isDirectory()) { return newDir; }

		// Directory doesn't exist? See if a legacy one does, and migrate.
		// No need for info logs here because configs are tied to RMS, which does log.
		File legacyDir = findLegacyConfigDir(configRoot, appname);
		if (legacyDir != null && legacyDir.exists() && legacyDir.isDirectory())
		{
			if (!configRoot.exists()) { configRoot.mkdirs(); }

			if (legacyDir.renameTo(newDir)) { return newDir; }
			else { return legacyDir; }
		}

		// Have we failed to create the path, AND migrate a legacy one? That's a problem...
		if (!newDir.exists() && !newDir.mkdirs())
		{
			Mobile.log(Mobile.LOG_ERROR, Config.class.getPackage().getName() + 
				": Problem Creating Config Path: " + newDir.getAbsolutePath());
		}

		return newDir;
	}

	private static File findLegacyConfigDir(File configRoot, String appname)
	{
		if (!configRoot.exists() || !configRoot.isDirectory()) { return null; }

		try
		{
			String fileEnc = System.getProperty("file.encoding");
			String targetEnc = fileEnc.equals(Mobile.supportedEncodings[Mobile.ISO_8859_1]) ? "UTF-8" : Mobile.textEncoding;
			String oldPath = new String((Mobile.getPlatform().dataPath + "./config/" + appname).getBytes(fileEnc), targetEnc);
			File dir = new File(oldPath);
			if (dir.exists() && dir.isDirectory()) { return dir; }
		}
		catch (Exception ignored) { }

		return null;
	}
}
