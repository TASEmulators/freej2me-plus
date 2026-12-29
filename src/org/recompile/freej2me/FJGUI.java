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

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FilenameFilter;

import java.util.ArrayList;
import java.util.Arrays;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.JMenuBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import javax.swing.border.TitledBorder;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.MobilePlatform;
import org.recompile.freej2me.debug.ObjectMemoryViewerDialog;
import org.recompile.freej2me.saves.SaveManager;
import org.recompile.freej2me.gamepad.GamepadReader;
import org.recompile.freej2me.gamepad.MacGamepadReader;
import org.recompile.freej2me.gamepad.LinuxGamepadReader;
import org.recompile.freej2me.gamepad.WindowsGamepadReader;

public final class FJGUI
{
	private static final int SQUARE = 0;
	private static final int PORTRAIT = 1;
	private static final int LANDSCAPE = 2;

	final String VERSION = "1.53";
	/* This is used to indicate to FreeJ2ME that it has to call "settingsChanged()" to apply changes made here */
	private boolean hasPendingChange;

	/* Indicates whether a jar file was loaded successfully */
	private boolean fileLoaded = false;
	private boolean firstLoad = true;
	private boolean allowRestartDialog = false;
	private boolean guiReady = false;

	/* String that points to the jar file that has to be loaded */
	String jarfile = "";
	String spfile = "";

	/* This is meant to be a local reference of FreeJ2ME's main frame */
	private JFrame main;

	/* And this is meant to be a local reference of FreeJ2ME's config */
	private Config config;

	/* AWT's main JMenuBar */
	final JMenuBar menuBar = new JMenuBar();

	/* JMenuBar's menus */
	final JMenu fileMenu = new JMenu(Internationalization.textFor("ui.menu.file", "File"));
	final JMenu optionMenu = new JMenu(Internationalization.textFor("ui.menu.settings", "Settings"));
	final JMenu speedHackMenu = new JMenu(Internationalization.textFor("ui.menu.speedhacks", "SpeedHacks"));
	final JMenu debugMenu = new JMenu(Internationalization.textFor("ui.menu.debug", "Debug"));

	/* Sub JMenus (for now, all of them are located in "Settings") */
	final JMenu fpsCap = new JMenu(Internationalization.textFor("ui.menu.settings.fpslimit", "FPS Limit"));
	final JMenu unlockFPSHack = new JMenu(Internationalization.textFor("ui.menu.settings.fpshack", "Unlock FPS Hack"));
	final JMenu showFPS = new JMenu(Internationalization.textFor("ui.menu.settings.fpscounter", "Show FPS Counter"));
	final JMenu phoneType = new JMenu(Internationalization.textFor("ui.menu.settings.keylayout", "Phone Key Layout"));
	final JMenu doJaVersion = new JMenu(Internationalization.textFor("ui.menu.settings.dojaapi", "DoJa API Version"));
	final JMenu numExclusiveSynths = new JMenu(Internationalization.textFor("ui.menu.settings.synths", "Number of MIDI Synthesizers"));
	final JMenu screenRotation = new JMenu(Internationalization.textFor("ui.menu.settings.rotation", "Screen Rotation (Ctrl+Alt+R)"));
	final JMenu backlightColor = new JMenu(Internationalization.textFor("ui.menu.settings.backlight", "Backlight Color"));
	final JMenu fontOffset = new JMenu(Internationalization.textFor("ui.menu.settings.fontoffset", "Font Size Offset"));

	public final String[] supportedResolutions = {"96x65","101x64","101x80","120x130","128x128","130x130","120x160","128x160","160x128","132x176","208x173","176x208","176x220","220x176","208x208","220x220","180x320","320x180","240x240","240x260","208x320","240x320","320x240","240x400","400x240","320x320","240x432","240x480","360x360","352x416","480x320","360x480","480x360","360x640","640x360","480x640","640x480","345x800","800x345","480x800","800x480", "480x854", "854x480"};

	/* JDialogs for resolution changes, restart notifications, MemStats and info about FreeJ2ME */
	final JDialog[] swingDialogs =
	{
		new JDialog(main , Internationalization.textFor("ui.dialog.res", "Set LCD Resolution"), true),
		new JDialog(main , Internationalization.textFor("ui.menu.settings.about", "About FreeJ2ME"), true),
		new JDialog(main, Internationalization.textFor("ui.menu.settings.memstat", "FreeJ2ME MemStat"), false),
		new JDialog(main, Internationalization.textFor("ui.dialog.restart", "Restart Required"), true),
		new JDialog(main, Internationalization.textFor("ui.dialog.keymap", "Key Mapping"), true),
		new JDialog(main, Internationalization.textFor("ui.dialog.console", "Console Log"), false),
		new JDialog(main, Internationalization.textFor("ui.compat.title", "Compatibility Settings"), false),
	};

	private ObjectMemoryViewerDialog memViewDialog = null;

	final JButton[] swingButtons =
	{
		new JButton(Internationalization.textFor("ui.btn.close", "Close")),
		new JButton(Internationalization.textFor("ui.btn.restartnow", "Restart Now")),
		new JButton(Internationalization.textFor("ui.btn.restartlater", "Restart later")),
		new JButton(Internationalization.textFor("ui.btn.apply", "Apply")),
		new JButton(Internationalization.textFor("ui.btn.cancel", "Cancel")),
		new JButton(Internationalization.textFor("ui.btn.closedialog", "Close Dialog")),
		new JButton(Internationalization.textFor("ui.btn.keyboard", "Keyboard")), // Toggles input layouts on the mapping screen
		new JButton(Internationalization.textFor("ui.btn.refresh", "Refresh")) // Gamepad refresh button
	};

	/* Log Level submenu */
	final JMenu logLevel = new JMenu(Internationalization.textFor("ui.menu.settings.loglevel", "Log Level"));

	/* Language submenu. Note: contents are built from available translation files. */
	final JMenu languageMenu = new JMenu(Internationalization.textFor("ui.menu.settings.language", "Language"));
	JCheckBoxMenuItem[] languageOptions;
	String[] languageValues;

	/* Main MascotCapsuleV3 submenu */
	final JMenu MCV3Settings = new JMenu(Internationalization.textFor("ui.menu.mcv3", "MascotCapsuleV3 Settings"));
	
	/* Main M3G submenu */
	final JMenu M3GSettings = new JMenu(Internationalization.textFor("ui.menu.m3g", "M3G Settings"));

	final JMenu m3gAAMenu = new JMenu(Internationalization.textFor("ui.menu.m3g.antialias", "Anti-Aliasing"));
	final JMenu m3gBilinearMenu = new JMenu(Internationalization.textFor("ui.menu.m3g.bilinear", "Bilinear Filtering"));
	final JMenu m3gDitheringMenu = new JMenu(Internationalization.textFor("ui.menu.m3g.dithering", "Dithering"));
	final JMenu m3gPerspCorrMenu = new JMenu(Internationalization.textFor("ui.menu.m3g.perspcorr", "Perspective Correction"));
	final JMenu m3gPerspCorrFactMenu = new JMenu(Internationalization.textFor("ui.menu.m3g.perspquality", "Perspective Correction Quality"));
	final JMenu m3gMipmapMenu = new JMenu(Internationalization.textFor("ui.menu.m3g.mipmap", "Mipmapping"));

	/* M3G Debug submenu */
	final JMenu M3GDebug = new JMenu(Internationalization.textFor("ui.menu.m3g.debug", "M3G Debugging"));

	/* M3G Debug submenu */
	final JMenu MCV3Debug = new JMenu(Internationalization.textFor("ui.menu.mcv3.debug", "MascotCapsuleV3 Debugging"));

	/* Input mapping keys */
	final JButton inputButtons[] = new JButton[]
	{
		new JButton("Q"),
		new JButton("W"),
		new JButton("Up"),
		new JButton("Left"),
		new JButton("Enter"),
		new JButton("Right"),
		new JButton("Down"),
		new JButton("NumPad-7"),
		new JButton("NumPad-8"),
		new JButton("NumPad-9"),
		new JButton("NumPad-4"),
		new JButton("NumPad-5"),
		new JButton("NumPad-6"),
		new JButton("NumPad-1"),
		new JButton("NumPad-2"),
		new JButton("NumPad-3"),
		new JButton("E"),
		new JButton("NumPad-0"),
		new JButton("R"),
		new JButton("A"),
		new JButton("Space"),
		new JButton("C"),
		new JButton("X"),
		new JButton("Z"),
		new JButton("N")
	};

	final JButton gamepadButtons[] = new JButton[]
	{
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton(""),
		new JButton("")
	};

	/* Array of inputs in order to support input remapping */
	public static int inputKeycodes[] = new int[]
	{
		KeyEvent.VK_Q, KeyEvent.VK_W,
		KeyEvent.VK_UP, KeyEvent.VK_LEFT, KeyEvent.VK_ENTER, KeyEvent.VK_RIGHT, KeyEvent.VK_DOWN,
		KeyEvent.VK_NUMPAD7, KeyEvent.VK_NUMPAD8, KeyEvent.VK_NUMPAD9,
		KeyEvent.VK_NUMPAD4, KeyEvent.VK_NUMPAD5, KeyEvent.VK_NUMPAD6,
		KeyEvent.VK_NUMPAD1, KeyEvent.VK_NUMPAD2, KeyEvent.VK_NUMPAD3,
		KeyEvent.VK_E, KeyEvent.VK_NUMPAD0, KeyEvent.VK_R, KeyEvent.VK_A,
		KeyEvent.VK_SPACE, KeyEvent.VK_C, KeyEvent.VK_X, KeyEvent.VK_Z, KeyEvent.VK_N
	};

	/* Gamepad inputs. Zeroed by default as these vary per joystick. */
	public static int gamepadKeycodes[] = new int[]
	{
		0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
		0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
	};

	public static String gamepadKeyNames[] = new String[]
	{
		"", "", "", "", "", "", "", "", "", "", "", "", "", "",
		"", "", "", "", "", "", "", "", "", "", ""
	};

	// Container for input mappings that allows swapping between keyboard and gamepad
	final CardLayout inputLayout = new CardLayout();
	final JPanel inputPanel = new JPanel(inputLayout);
	final JTextArea gamepadName = new JTextArea("Pad: None");
	static GamepadReader gamepadReader = null;
	private static Thread gamepadThread = null;

	/* Items for each of the bar's JMenus */
	final UIListener menuItemListener = new UIListener(this);

	final JMenuItem aboutMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.settings.about", "About FreeJ2ME"));
	final JMenuItem resChangeMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.settings.resolution", "Change Phone Resolution"));

	final JMenuItem openMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.file.open", "Open JAR / JAD / KJX / MSD File"));
	final JMenuItem openSpMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.file.opendoja", "Open DoJa SP / SP0 File"));
	final JMenuItem restartMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.file.restart", "Restart Running App"));
	final JMenuItem closeMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.file.close", "Close Running App"));
	final JMenuItem scrShot = new JMenuItem(Internationalization.textFor("ui.menu.file.screenshot", "Take Screenshot"));
	final JMenuItem pauseRes = new JMenuItem(Internationalization.textFor("ui.menu.file.pause", "Pause / Resume"));
	final JMenuItem bgFgMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.file.bgfg", "Move App to BG/FG"));
	final JMenuItem exitMenuItem = new JMenuItem(Internationalization.textFor("ui.menu.file.exit", "Exit FreeJ2ME"));
	final JMenuItem mapInputs = new JMenuItem(Internationalization.textFor("ui.menu.file.inputs", "Manage Inputs"));
	final JMenuItem compatSettingsMenu = new JMenuItem(Internationalization.textFor("ui.compat.title", "Compatibility Settings"));
	final JMenuItem netplayMenu = new JMenuItem(Internationalization.textFor("ui.menu.file.netplay", "Netplay - Find Players"));
	final JMenuItem saveManagerMenu = new JMenuItem(Internationalization.textFor("ui.menu.file.saves", "Save Manager"));
	final JMenu recentMenu = new JMenu(Internationalization.textFor("ui.menu.file.recent", "Open Recent"));

	final JMenuItem showPlayer = new JMenuItem(Internationalization.textFor("ui.menu.file.player", "J2ME Media Player"));

	final JCheckBoxMenuItem fullScreen = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.file.fullscreen", "Toggle Fullscreen (Ctrl+Alt+F)"), false);
	final JCheckBoxMenuItem enableAudio = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.settings.audio", "Enable Audio"), true);
	final JCheckBoxMenuItem enableNetworking = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.settings.networking", "Enable Networking"), false);
	final JCheckBoxMenuItem useCustomMidi = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.settings.soundfont", "Use custom midi soundfont"), false);

	final JCheckBoxMenuItem[] exclusiveSynths =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.synths1", "1 Synthesizer"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.synths2", "2 Synthesizers"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.synths3", "3 Synthesizers"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.synths4", "4 Synthesizers"), true)
	};
	final String[] excSynthValues = {"1", "2", "3", "4"};
	
	final JCheckBoxMenuItem useCustomFont = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.settings.textfont", "Use custom text font"), false);

	final JCheckBoxMenuItem[] dojaVersions =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja10", "DoJa-1.0"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja20", "DoJa-2.0 & 1.5 OE"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja30", "DoJa-3.0 & 2.5 OE"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja35", "DoJa-3.5"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja40", "DoJa-4.0"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja41", "DoJa-4.1"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja50", "DoJa-5.0"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.doja51", "DoJa-5.1"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.star10", "Star-1.0"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.star11", "Star-1.1"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.star12", "Star-1.2"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.star13", "Star-1.3"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.star15", "Star-1.5"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.star20", "Star-2.0"), true)
	};
	final String[] dojaVersionValues = {"10", "20", "30", "35", "40", "41", "50", "51", "100", "110", "120", "130", "150", "200"};

	final JCheckBoxMenuItem[] rotations =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.norotation", "No rotation"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.rot90", "90 degrees"),  false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.rot180", "180 degrees"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.rot270", "270 degrees"), false)
	};
	final String[] rotationValues = {"0", "90", "180", "270"};

	final JCheckBoxMenuItem[] layoutOptions =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.default", "Default"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.blackberry", "BlackBerry 8xxx/9xxx"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.kddi", "KDDI"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.lg", "LG"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.motorola", "Motorola/SoftBank/Sharp"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.motov8", "Motorola V8"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.mototriplets", "Motorola Triplets"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.motoa1000", "Motorola A1000"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.motoident", "Motorola iDEN"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.nokia", "Nokia Full Keyboard"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.sagem", "Sagem"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.siemens", "Siemens"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.pad.skt", "SKT"), false)
	};
	final String[] layoutValues = {"Standard", "BlackBerry89", "KDDI", "LG", "Motorola", "MotoV8", "MotoTriplets", "MotoA1000", "MotoiDEN", "NokiaKeyboard", "Sagem", "Siemens", "SKT"};

	final JCheckBoxMenuItem[] backlightOptions =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.white", "White/Disabled"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.green", "Green"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.cyan", "Cyan"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.orange", "Orange"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.violet", "Violet"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.red", "Red"), false)
	};
	final String[] backlightValues = {"Disabled", "Green", "Cyan", "Orange", "Violet", "Red"};

	final JCheckBoxMenuItem[] fpsOptions =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.nolimit", "No Limit"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.60", "60 FPS"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.55", "55 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.50", "50 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.45", "45 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.40", "40 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.35", "35 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.30", "30 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.25", "25 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.20", "20 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.15", "15 FPS"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.fps.10", "10 FPS"), false)
	};
	final String[] fpsValues = {"0", "60", "55", "50", "45", "40", "35", "30", "25", "20", "15", "10"};

	final JCheckBoxMenuItem[] fpsHackOptions =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.disabled", "Disabled"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.safe", "Safe"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.extended", "Extended"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.aggressive", "Aggressive"), false)
	};
	final String[] fpsHackValues = {"Disabled", "Safe", "Extended", "Aggressive"};

	final JCheckBoxMenuItem[] fpsCounterPos =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.off", "Off"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.topleft", "Top Left"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.topright", "Top Right"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.bottomleft", "Bottom Left"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.bottomright", "Bottom Right"), false)
	};
	final String[] showFPSValues = {"Off", "TopLeft", "TopRight", "BottomLeft", "BottomRight"};

	final JCheckBoxMenuItem[] fontOffsets =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.n4pt", "-4pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.n3pt", "-3pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.n2pt", "-2pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.n1pt", "-1pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.0pt", "0pt (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.1pt", "1pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.2pt", "2pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.3pt", "3pt"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.4pt", "4pt"), false)
	};
	final String[] fontOffsetValues = {"-4", "-3", "-2", "-1", "0", "1", "2", "3", "4"};

	final JCheckBoxMenuItem[] logLevels =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.disabled", "Disabled"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug", "Debug"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.info", "Info"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.warning", "Warning"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.error", "Error"), false)
	};
	final String[] logLevelValues = {"0", "1", "2", "3", "4"};

	// Speedhacks
	final JCheckBoxMenuItem noAlphaOnBlankImages = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.alpha", "No alpha on blank images"), false);
	final JCheckBoxMenuItem noPCMUpsampling = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.pcm", "Disable PCM Upsampling"), false);

	// MascotCapsuleV3 JMenu
	final JCheckBoxMenuItem MCV3HalfRes = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.halfres", "Halve Resolution"), false);
	final JCheckBoxMenuItem MCV3NoLighting = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.nolighting", "Disable lighting"), false);
	final JCheckBoxMenuItem MCV3PerspectiveCorrection = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.perspcorr", "Enable Perspective Correction"), true);

	// M3G JMenu
	final JCheckBoxMenuItem M3GHalfRes = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.halfres", "Halve Resolution"), false);
	final JCheckBoxMenuItem M3GDisableFog = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.speedhacks.nofog", "Disable Fog"), false);
	final JCheckBoxMenuItem[] m3gAntiAliasValues =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.alwaysdisabled", "Always Disabled"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.appcontrolled", "App-Controlled (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.forceenabled", "Force-Enabled"), false)
	};
	final JCheckBoxMenuItem[] m3gBilinearValues =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.alwaysdisabled", "Always Disabled"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.appcontrolled", "App-Controlled (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.forceenabled", "Force-Enabled"), false)
	};
	final JCheckBoxMenuItem[] m3gDitheringValues =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.alwaysdisabled", "Always Disabled"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.appcontrolled", "App-Controlled (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.forceenabled", "Force-Enabled"), false)
	};
	final JCheckBoxMenuItem[] m3gPerspCorrValues =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.alwaysdisabled", "Always Disabled"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.appcontrolled", "App-Controlled (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.forceenabled", "Force-Enabled"), false)
	};
	final String[] m3gCommonSettingValues = {"off", "app", "on"};

	final JCheckBoxMenuItem[] m3gPerspCorrFactorValues =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.extra", "Extra"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.high", "High (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.average", "Average"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.low", "Low"), false)
	};
	final String[] m3gPFactorSettingValues = {"extra", "high", "medium", "low"};

	final JCheckBoxMenuItem[] m3gMipmapValues =
	{
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.alwaysdisabled", "Always Disabled"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.appcontrolled", "App-Controlled (Default)"), true),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.nearest", "Force-Nearest"), false),
		new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.linear", "Force-Linear"), false)
	};
	final String[] m3gMipmapSettingValues = {"off", "app", "nearest", "linear"};

	// Compatibility settings
	final JCheckBox fantasyZoneFix = new JCheckBox(Internationalization.textFor("ui.compat.fantasyzone.title", "Fix for Fantasy Zone 176x208 mirroring"), false);
	final JCheckBox transToOriginOnReset = new JCheckBox(Internationalization.textFor("ui.compat.gfxreset.title", "Translate to origin on Graphics reset"), false);
	final JCheckBox immediateRepaints = new JCheckBox(Internationalization.textFor("ui.compat.repaints.title", "Process Canvas repaints immediately"), false);
	final JCheckBox repaintOnSetCurrent = new JCheckBox(Internationalization.textFor("ui.compat.setcurrent.title", "Repaint on Display setCurrent"), false);
	final JCheckBox doNotTranslateDrawRGB = new JCheckBox(Internationalization.textFor("ui.compat.drawrgb.title", "Don't translate drawRGB calls"), false);
	final JCheckBox overridePlatChecks = new JCheckBox(Internationalization.textFor("ui.compat.platform.title", "Override Mobile Platform checks"), true);
	final JCheckBox siemensFriendlyDrawing = new JCheckBox(Internationalization.textFor("ui.compat.siemens.title", "Siemens-friendly drawing methods"), false);
	final JCheckBox ignoreVolumeChanges = new JCheckBox(Internationalization.textFor("ui.compat.volume.title", "Ignore volume change requests"), false);
	final JCheckBox MCV3HorFovFix = new JCheckBox(Internationalization.textFor("ui.compat.mcv3fov.title", "MascotCapsuleV3 Horizontal FOV Fix"), false);
	final JCheckBox nightbikefix = new JCheckBox(Internationalization.textFor("ui.compat.vcenter.title", "Allow VCENTER anchor flag on strings"), false);
	final JCheckBox makeFieldsVolatile = new JCheckBox(Internationalization.textFor("ui.compat.volatile.title", "Make all MIDlet fields volatile"), true);
	final JCheckBox unsyncMethods = new JCheckBox(Internationalization.textFor("ui.compat.unsync.title", "Un-sync MIDlet methods"), false);

	final JCheckBoxMenuItem deleteTemporaryKJXFiles = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.kjx", "Delete KJX files' temporary JAR/JAD"), true);
	final JCheckBoxMenuItem dumpAudioData = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.audio", "Dump Audio Streams"), false);
	final JCheckBoxMenuItem dumpGraphicsData = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.graphics", "Dump Graphics Objects"), false);
	final JCheckBoxMenuItem showDebugWindows = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.windows", "Show Debug Windows"), false);
	final JCheckBoxMenuItem viewObjectsInMemory = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.objects", "View Objects in Memory"), false);

	// M3G Debugging
	final JCheckBoxMenuItem M3GUntextured = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.vertex", "Draw Only Vertex Colors"), false);
	final JCheckBoxMenuItem M3GWireframe = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.wireframe", "Wireframe Mode"), false);

	// MascotCapsuleV3 Debugging
	final JCheckBoxMenuItem MCV3ShowHeapUsage = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.heap", "Show Heap Usage"), false);
	final JCheckBoxMenuItem MCV3ShowTimeMetrics = new JCheckBoxMenuItem(Internationalization.textFor("ui.menu.debug.timemetrics", "Show Time Metrics"), false);

	final JTextArea logArea = new JTextArea();
	final JTextArea memArea = new JTextArea();
	final Font dialogFont = new Font("Dialog", Font.BOLD, 12);

	private StringBuilder debugContent = null;
	private BufferedReader logReader = null;

	public FJGUI(Config config)
	{
		this.config = config;

		final String[] supportedLangs = Internationalization.getAvailableLanguages();
		languageOptions = new JCheckBoxMenuItem[supportedLangs.length + 1];
		languageValues = new String[supportedLangs.length + 1];

		languageOptions[0] = new JCheckBoxMenuItem(Internationalization.textFor("ui.opt.language.auto", "Automatic (system)"), false);
		languageValues[0] = "auto";

		for (int i = 0; i < supportedLangs.length; i++)
		{
			languageOptions[i + 1] = new JCheckBoxMenuItem(Internationalization.getLanguageName(supportedLangs[i]), false);
			languageValues[i + 1] = supportedLangs[i];
		}

		debugContent = new StringBuilder();
		try { logReader = new BufferedReader(new FileReader(Mobile.logFile)); }
		catch(Exception e) { System.out.println("Failed to create log window writer:" + e.getMessage()); }

		// Flatten those buttons, their default look is pretty ugly.
		for(int i = 0; i < swingButtons.length; i++) { flattenButton(swingButtons[i]); }

		// Input buttons get a smaller font and tighter insets as well.
		for(int i = 0; i < inputButtons.length; i++)
		{
			inputButtons[i].setMargin(new Insets(0, 0, 0, 0));
			inputButtons[i].setFont(new Font("Dialog", Font.BOLD, 10));
			flattenButton(inputButtons[i]);

			gamepadButtons[i].setMargin(new Insets(0, 0, 0, 0));
			gamepadButtons[i].setFont(new Font("Dialog", Font.BOLD, 10));
			flattenButton(gamepadButtons[i]);
		}
		// Same for the gamepad refresh button
		swingButtons[7].setMargin(new Insets(0, 0, 0, 0));
		swingButtons[7].setFont(new Font("Dialog", Font.BOLD, 10));
		flattenButton(swingButtons[7]);

		// The gamepad name area on the input map menu must only span 1 row.
		gamepadName.setRows(1);
		gamepadName.setEditable(false);
		gamepadName.setForeground(Color.BLACK);
		gamepadName.setBackground(new Color(238, 238, 238));
		gamepadName.setFont(new Font("Dialog", Font.BOLD, 10));

			JPanel aboutPanel = new JPanel();
		aboutPanel.setLayout(new BoxLayout(aboutPanel, BoxLayout.Y_AXIS));

		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.title", "FreeJ2ME-Plus - Java ME emulator"))));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.version", "Version v") + VERSION)));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.rule", "--------------------------------"))));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.authors", "Original Project Authors:"))));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.author1", "David Richardson (Recompile)"))));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.author2", "Saket Dandawate (hex007)"))));
		// Yes, this looks stupid, and IT IS. Should make this a separator or something later... maybe overhaul the
		// whole "About" dialog at some point.
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.rule", "--------------------------------"))));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.maintainer", "Plus Fork Maintainer:"))));
		aboutPanel.add(aboutRow(new JLabel(Internationalization.textFor("ui.about.maintainer1", "Paulo Sousa (AShiningRay)"))));

		JPanel aboutCloseRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 4));
		aboutCloseRow.add(swingButtons[0]);
		aboutPanel.add(aboutCloseRow);
		
		swingDialogs[1].setLayout(new BorderLayout());
		swingDialogs[1].add(aboutPanel, BorderLayout.CENTER);
		swingDialogs[1].setUndecorated(true); /* Whenever a JDialog is undecorated, it's because it's meant to look like an internal menu on FreeJ2ME's main JFrame */
		swingDialogs[1].setResizable(false);
		packDialog(swingDialogs[1], 240, 185);

		// Resolution change menu, now also a grid with buttons in it, just like
		// compat settings.
		JPanel resHeader = new JPanel();
		resHeader.setLayout(new BoxLayout(resHeader, BoxLayout.Y_AXIS));
		resHeader.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));

		JLabel resTitle = new JLabel(Internationalization.textFor("ui.res.title", "Mobile Resolution Selector"));
		resTitle.setFont(new Font("Dialog", Font.BOLD, 16));
		resTitle.setAlignmentX(Component.CENTER_ALIGNMENT);

		JLabel resLabel = new JLabel(wrapLabelCentered(Internationalization.textFor("ui.res.subtitle", "Click a button below to set the phone's resolution"), 370));
		resLabel.setFont(new Font("Dialog", Font.PLAIN, 14));
		resLabel.setForeground(Color.DARK_GRAY);
		resLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

		resHeader.add(resTitle);
		resHeader.add(resLabel);

		JPanel squareCard = createResolutionCard(Internationalization.textFor("ui.res.square", "Square"), filterResolutions(SQUARE));
		JPanel portraitCard = createResolutionCard(Internationalization.textFor("ui.res.portrait", "Portrait"), filterResolutions(PORTRAIT));
		JPanel landscapeCard = createResolutionCard(Internationalization.textFor("ui.res.landscape", "Landscape"), filterResolutions(LANDSCAPE));

		JPanel resGrid = new JPanel(new GridLayout(1, 3, 2, 2));
		resGrid.setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
		resGrid.add(portraitCard);
		resGrid.add(landscapeCard);
		resGrid.add(squareCard);

		JPanel resContainer = new JPanel(new BorderLayout());
		resContainer.add(resGrid, BorderLayout.NORTH);

		JScrollPane resScroll = new JScrollPane(resContainer);
		resScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		resScroll.getVerticalScrollBar().setUnitIncrement(12);
		resScroll.setBorder(null);

		swingDialogs[0].getContentPane().removeAll();
		swingDialogs[0].setUndecorated(true);
		swingDialogs[0].setSize(400, 400);
		swingDialogs[0].setLayout(new BorderLayout());
		swingDialogs[0].add(resHeader, BorderLayout.NORTH);
		swingDialogs[0].add(resScroll, BorderLayout.CENTER);

		// Setup the key mapping dialog, a separate method for this is much
		// cleaner since it's quite a big menu and now there are two layouts
		// (keyboard and gamepad)
		setupKeyMappingDialog();
		packDialog(swingDialogs[4], 280, 410);

		// Restart Required Dialog
		swingDialogs[3].setLayout(new BorderLayout(0, 10));
		swingDialogs[3].setUndecorated(true);
		swingDialogs[3].setBackground(new Color(238, 238, 238));
		JLabel restartLabel = new JLabel(Internationalization.textFor("ui.dialog.restart.text",
			"This change requires a restart to apply!"), SwingConstants.CENTER);
		swingDialogs[3].add(restartLabel, BorderLayout.NORTH);

		swingButtons[1].setForeground(Color.BLUE);
		swingButtons[2].setForeground(Color.RED);

		JPanel restartButtons = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
		restartButtons.add(swingButtons[1]);
		restartButtons.add(swingButtons[2]);

		swingDialogs[3].add(restartButtons, BorderLayout.CENTER);
		packDialog(swingDialogs[3], 240, 80);

		// Mem stats window
		memArea.setEditable(false); // Make the log area read-only

		JScrollPane memScrollPane = new JScrollPane(memArea);
		memScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);

		swingDialogs[2].setLayout(new BorderLayout());
		swingDialogs[2].setUndecorated(true);
		swingDialogs[2].setFont(dialogFont);
		swingDialogs[2].setResizable(false);

		swingDialogs[2].add(memScrollPane, BorderLayout.CENTER);
		packDialog(swingDialogs[2], 200, 80);

		// Console Log window
		logArea.setEditable(false); // Make the log area read-only

		JScrollPane logScrollPane = new JScrollPane(logArea);
		logScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);

		swingDialogs[5].setLayout(new BorderLayout());
		swingDialogs[5].setUndecorated(true);
		swingDialogs[5].setSize(600, 320);
		swingDialogs[5].setFont(dialogFont);
		swingDialogs[5].setResizable(false);
		swingDialogs[5].add(logScrollPane, BorderLayout.CENTER);

		// Compatibility settings are a dialog now, for much better readability
		swingDialogs[6].getContentPane().removeAll();
		swingDialogs[6].setLayout(new BorderLayout());
		swingDialogs[6].setSize(640, 480);
		swingDialogs[6].setResizable(false);
		swingDialogs[6].setUndecorated(true);

		JPanel headerPanel = new JPanel();
		headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.Y_AXIS));
		headerPanel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		JLabel titleLabel = new JLabel(Internationalization.textFor("ui.compat.title", "Compatibility Settings"));
		titleLabel.setFont(new Font("Dialog", Font.BOLD, 16));
		titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

		JLabel descLabel = new JLabel(Internationalization.textFor("ui.compat.subtitle", "FreeJ2ME-Plus settings that help some apps work better at the expense of breaking others."));
		descLabel.setFont(new Font("Dialog", Font.PLAIN, 14));
		descLabel.setForeground(Color.DARK_GRAY);
		descLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

		headerPanel.add(titleLabel);
		headerPanel.add(Box.createVerticalStrut(4));
		headerPanel.add(descLabel);

		// 2-Column Grid Panel, packs enough horizontal information without
		// cluttering too much (and 1 column would make this a long list)
		JPanel gridPanel = new JPanel(new GridLayout(0, 2, 4, 4));
		gridPanel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

		// Add setting entries into the settings' grid
		gridPanel.add(createSettingCard(fantasyZoneFix, Internationalization.textFor("ui.compat.fantasyzone.title", "Fix for Fantasy Zone 176x208 mirroring"),
			Internationalization.textFor("ui.compat.fantasyzone.desc", "Fantasy Zone 176x208's MIDP version goes entirely out of spec with its mirroring operation, and is broken even on real devices. This setting fixes it at the expense of breaking other applications that use the same draw path for S40 and match the expected behavior.")));
		gridPanel.add(createSettingCard(transToOriginOnReset, Internationalization.textFor("ui.compat.gfxreset.title", "Translate to origin on Graphics reset"),
			Internationalization.textFor("ui.compat.gfxreset.desc", "Some apps rely on the graphics object being translated to the origin before every draw as opposed to managing that state themselves. This compatibility setting helps with that, and any case where the drawn area keeps moving in any given direction for unknown reasons.")));
		gridPanel.add(createSettingCard(immediateRepaints, Internationalization.textFor("ui.compat.repaints.title", "Process Canvas repaints immediately"),
			Internationalization.textFor("ui.compat.repaints.desc", "By default, J2ME expects canvas repaints to be queued up, and applications can either request serviceRepaints() or use serial calls to synchronize rendering. However, this setting may help cases where an app is freezing by deadlocking on event sync.")));
		gridPanel.add(createSettingCard(repaintOnSetCurrent, Internationalization.textFor("ui.compat.setcurrent.title", "Repaint on Display setCurrent"),
			Internationalization.textFor("ui.compat.setcurrent.desc", "By default, J2ME never explicitly makes a Canvas repaint itself when it is brought to the screen (set as current), the apps should do so when appropriate. This setting forces repaints to happen in that case, fixing apps that would get stuck in a blank or black screen at boot.")));
		gridPanel.add(createSettingCard(makeFieldsVolatile, Internationalization.textFor("ui.compat.volatile.title", "Make all MIDlet fields volatile"),
			Internationalization.textFor("ui.compat.volatile.desc", "Marking fields as volatile helps with thread visibility and fixes multiple instances of deadlocks and random freezing. So far, this flag fixes far more apps than it breaks, so it's enabled by default... try disabling if you find an app that freezes and other flags don't help it.")));
		gridPanel.add(createSettingCard(unsyncMethods, Internationalization.textFor("ui.compat.unsync.title", "Un-sync MIDlet methods"),
			Internationalization.textFor("ui.compat.unsync.desc", "It is expected that an application using the Synchronized keyword in its methods knows what it's doing. Some apps like Phantom Spider 3D don't, and the result is a deadlock on the audio thread. Enabling this might help fix some instances of freezing.")));
		gridPanel.add(createSettingCard(doNotTranslateDrawRGB, Internationalization.textFor("ui.compat.drawrgb.title", "Don't translate drawRGB calls"),
			Internationalization.textFor("ui.compat.drawrgb.desc", "By default, J2ME drawRGB calls are affected by the graphics translation. However, Peggle for Sony Ericsson expects those to NOT be translated while Nokia versions work normally, this is also replicated in real hardware. Use this setting whenever objects are missing in Sony Ericsson apps.")));
		gridPanel.add(createSettingCard(overridePlatChecks, Internationalization.textFor("ui.compat.platform.title", "Override Mobile Platform checks"),
			Internationalization.textFor("ui.compat.platform.desc", "Some applications check against specific platform strings (such as 'Nokia', 'Siemens S60'). This setting overrides any platform strings by FreeJ2ME's own to allow apps that check against specific devices to boot. This option helps far more than breaks, so it's on by default.")));
		gridPanel.add(createSettingCard(siemensFriendlyDrawing, Internationalization.textFor("ui.compat.siemens.title", "Siemens-friendly drawing methods"),
			Internationalization.textFor("ui.compat.siemens.desc", "MIDP-Compliant J2ME drawing operations do not need to check for negative translation values in order to draw images properly. However, some Siemens apps like STCC (Swedish Touring Car Championship) won't work properly with the default behavior. This option works around it, but will break other apps.")));
		gridPanel.add(createSettingCard(ignoreVolumeChanges, Internationalization.textFor("ui.compat.volume.title", "Ignore volume change requests"),
			Internationalization.textFor("ui.compat.volume.desc", "Media playback is probably the J2ME subsystem whose implementation and utilization varies the most by vendor. Some applications go as far as setting volume changes to streams they already stopped beforehand, which can cause playback issues. Enabling this option helps work around this.")));
		gridPanel.add(createSettingCard(MCV3HorFovFix, Internationalization.textFor("ui.compat.mcv3fov.title", "MascotCapsuleV3 Horizontal FOV Fix"),
			Internationalization.textFor("ui.compat.mcv3fov.desc", "Might help games meant for portrait resolutions work better in landscape resolutions. Usually not needed unless you're running a game that uses this 3D engine, and is forcing a different resolution than the app's expected one.")));
		gridPanel.add(createSettingCard(nightbikefix, Internationalization.textFor("ui.compat.vcenter.title", "Allow VCENTER anchor flag on strings"),
			Internationalization.textFor("ui.compat.vcenter.desc", "Allows the VCENTER anchoring flag to be used for string rendering, which is not allowed in MIDP spec but some vendors like J-Phone/SoftBank do seem to allow it. Fixes NightBike, SD Gundam Battle and maybe a few others.")));

		// Wrap grid in container so it doesn't stretch items infinitely
		JPanel containerPanel = new JPanel(new BorderLayout());
		containerPanel.add(gridPanel, BorderLayout.NORTH);

		JScrollPane scrollPane = new JScrollPane(containerPanel);
		scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.getVerticalScrollBar().setUnitIncrement(12);
		scrollPane.setBorder(null);

		JPanel closePanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 5));
		closePanel.add(swingButtons[5]);

		swingDialogs[6].add(headerPanel, BorderLayout.NORTH);
		swingDialogs[6].add(scrollPane, BorderLayout.CENTER);
		swingDialogs[6].add(closePanel, BorderLayout.SOUTH);

		memViewDialog = new ObjectMemoryViewerDialog(main);

		// Setup actions
		openMenuItem.setActionCommand("Open");
		openSpMenuItem.setActionCommand("OpenSp");
		restartMenuItem.setActionCommand("RestartNow");
		closeMenuItem.setActionCommand("Close");
		bgFgMenuItem.setActionCommand("MoveBGFG");
		scrShot.setActionCommand("Screenshot");
		pauseRes.setActionCommand("PauseResume");
		exitMenuItem.setActionCommand("Exit");
		aboutMenuItem.setActionCommand("AboutMenu");
		resChangeMenuItem.setActionCommand("ChangeResolution");
		swingButtons[0].setActionCommand("CloseAboutMenu");
		swingButtons[1].setActionCommand("RestartNow");
		swingButtons[2].setActionCommand("RestartLater");
		mapInputs.setActionCommand("MapInputs");
		compatSettingsMenu.setActionCommand("CompatSettings");
		netplayMenu.setActionCommand("Netplay");
		saveManagerMenu.setActionCommand("SaveManager");
		swingButtons[3].setActionCommand("ApplyInputs");
		swingButtons[4].setActionCommand("CancelInputs");
		swingButtons[5].setActionCommand("CloseCompat");

		showPlayer.setActionCommand("ShowPlayer");

		openMenuItem.addActionListener(menuItemListener);
		openSpMenuItem.addActionListener(menuItemListener);
		netplayMenu.addActionListener(menuItemListener);
		saveManagerMenu.addActionListener(menuItemListener);
		restartMenuItem.addActionListener(menuItemListener);
		closeMenuItem.addActionListener(menuItemListener);
		bgFgMenuItem.addActionListener(menuItemListener);
		scrShot.addActionListener(menuItemListener);
		pauseRes.addActionListener(menuItemListener);
		exitMenuItem.addActionListener(menuItemListener);
		aboutMenuItem.addActionListener(menuItemListener);
		resChangeMenuItem.addActionListener(menuItemListener);
		swingButtons[0].addActionListener(menuItemListener);
		swingButtons[1].addActionListener(menuItemListener);
		swingButtons[2].addActionListener(menuItemListener);
		mapInputs.addActionListener(menuItemListener);
		compatSettingsMenu.addActionListener(menuItemListener);
		swingButtons[3].addActionListener(menuItemListener);
		swingButtons[4].addActionListener(menuItemListener);
		swingButtons[5].addActionListener(menuItemListener);
		showPlayer.addActionListener(menuItemListener);

		addInputButtonListeners(false);
		addInputButtonListeners(true);

		buildMenuBar();

		setActionListeners();

		for(int i = 0; i < swingDialogs.length; i++) { swingDialogs[i].dispose(); }
		memViewDialog.dispose();
	}

	public static void flattenButton(JButton button)
	{
		button.setContentAreaFilled(false);        // Removes the default gradient fill
		button.setOpaque(true);                    // Allows background color to fill cleanly
		button.setBackground(new Color(220, 220, 220)); // Sets a solid flat background
	}

	public void setupKeyMappingDialog()
	{
		JDialog dialog = swingDialogs[4];
		dialog.getContentPane().removeAll();
		dialog.setLayout(new BoxLayout(dialog.getContentPane(), BoxLayout.Y_AXIS));
		dialog.setResizable(false);

		// Header Label
		JLabel headerLabel = new JLabel(Internationalization.textFor("ui.keymap.hint", "Click any button below to map keys"), SwingConstants.CENTER);
		headerLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
		headerLabel.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));

		// Action Panel (Apply, Cancel + Mode Toggle)
		JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
		swingButtons[3].setForeground(Color.BLUE); // Apply
		swingButtons[4].setForeground(Color.RED);  // Cancel

		// Input Layout Toggle action
		swingButtons[6].setActionCommand("ToggleInputLayout");
		swingButtons[6].addActionListener(menuItemListener);

		actionPanel.add(swingButtons[3]);
		actionPanel.add(swingButtons[4]);
		actionPanel.add(swingButtons[6]);

		// Add both input layouts into the card layout
		inputPanel.add(createInputPanel(inputButtons, false), "KEYBOARD");
		inputPanel.add(createInputPanel(gamepadButtons, true), "GAMEPAD");

		// Assemble the input dialog itself
		dialog.add(headerLabel);
		dialog.add(actionPanel);
		dialog.add(Box.createVerticalStrut(8));
		dialog.add(new JSeparator(JSeparator.HORIZONTAL));
		dialog.add(Box.createVerticalStrut(8));

		dialog.add(inputPanel);

		dialog.invalidate();
		dialog.pack();
		dialog.repaint();
	}

	// Rather than duplicating code, the input map panel goes through this
	// method to build both the Keyboard and Gamepad layouts.
	private JPanel createInputPanel(JButton[] buttons, boolean isGamepad)
	{
		JPanel container = new JPanel();
		container.setLayout(new BoxLayout(container, BoxLayout.Y_AXIS));

		// Gamepad Mode has an extra row with device name and a "Refresh" button
		if (isGamepad)
		{
			// Create a horizontal row panel
			JPanel devicePanel = new JPanel(new BorderLayout(4, 0));

			// Align the extra row's width with the main panel, otherwise it'll
			// clip into the window's edges.
			devicePanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));

			// Gamepad device refresh action.
			swingButtons[7].setActionCommand("RefreshGamepads");
			swingButtons[7].addActionListener(menuItemListener);

			// Click it so that FreeJ2ME+ loads with a gamepad already present
			// if available (makes debugging this easier, and also improves UX)
			swingButtons[7].doClick();

			devicePanel.add(gamepadName, BorderLayout.CENTER);
			devicePanel.add(swingButtons[7], BorderLayout.EAST);

			container.add(devicePanel);
			container.add(Box.createVerticalStrut(4)); // Gap before phone grid
		}

		// Phone Grid
		JPanel phonePanel = new JPanel(new GridLayout(0, 3, 3, 3));
		phonePanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 240));

		phonePanel.add(buttons[0]); // Soft Left (Q)
		phonePanel.add(new JLabel(""));
		phonePanel.add(buttons[1]); // Soft Right (W)

		phonePanel.add(new JLabel(""));
		phonePanel.add(buttons[2]); // Up
		phonePanel.add(new JLabel(""));

		phonePanel.add(buttons[3]); // Left
		phonePanel.add(buttons[4]); // Enter/OK
		phonePanel.add(buttons[5]); // Right

		phonePanel.add(new JLabel(""));
		phonePanel.add(buttons[6]); // Down
		phonePanel.add(new JLabel(""));

		phonePanel.add(new JLabel(Internationalization.textFor("ui.keymap.clr", "CLR KEY:"), SwingConstants.RIGHT));
		phonePanel.add(buttons[19]); // Clear (A)
		phonePanel.add(new JLabel(""));

		if(!isGamepad)
		{
			phonePanel.add(new JLabel(""));
			phonePanel.add(new JLabel(""));
			phonePanel.add(new JLabel(""));
		}

		// Numpad keys
		phonePanel.add(buttons[7]);  phonePanel.add(buttons[8]);  phonePanel.add(buttons[9]);
		phonePanel.add(buttons[10]); phonePanel.add(buttons[11]); phonePanel.add(buttons[12]);
		phonePanel.add(buttons[13]); phonePanel.add(buttons[14]); phonePanel.add(buttons[15]);
		phonePanel.add(buttons[16]); phonePanel.add(buttons[17]); phonePanel.add(buttons[18]);

		// Hotkey section
		JPanel hotkeyHeader = new JPanel(new FlowLayout(FlowLayout.CENTER));
		hotkeyHeader.add(new JLabel(Internationalization.textFor("ui.keymap.hotkeys", "Hotkeys")));
		hotkeyHeader.add(new JLabel(Internationalization.textFor("ui.keymap.ctrlalt", "(Ctrl+Alt+*)")));

		JPanel hotkeyGrid = new JPanel(new GridLayout(4, 3, 2, 2));
		hotkeyGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 50));

		hotkeyGrid.add(new JLabel(Internationalization.textFor("ui.keymap.fastfwd", "Fast-Fwd"), SwingConstants.CENTER));
		hotkeyGrid.add(new JLabel(Internationalization.textFor("ui.keymap.screenshot", "Screenshot"), SwingConstants.CENTER));
		hotkeyGrid.add(new JLabel(Internationalization.textFor("ui.keymap.pause", "(Un)Pause"), SwingConstants.CENTER));

		hotkeyGrid.add(buttons[20]);
		hotkeyGrid.add(buttons[21]);
		hotkeyGrid.add(buttons[22]);

		hotkeyGrid.add(new JLabel(Internationalization.textFor("ui.keymap.bgfg", "MIDP FG/BG"), SwingConstants.CENTER));
		hotkeyGrid.add(new JLabel(Internationalization.textFor("ui.keymap.nextframe", "Next Frame"), SwingConstants.CENTER));
		hotkeyGrid.add(new JLabel(" ", SwingConstants.CENTER));

		hotkeyGrid.add(buttons[23]);
		hotkeyGrid.add(buttons[24]);

		// Stack sub-panels
		container.add(phonePanel);
		container.add(Box.createVerticalStrut(8));
		container.add(new JSeparator(JSeparator.HORIZONTAL));
		container.add(Box.createVerticalStrut(5));
		container.add(hotkeyHeader);
		container.add(hotkeyGrid);

		return container;
	}

	public void updateDialogLocations(JFrame mainFrame)
	{
		swingDialogs[2].setLocation(mainFrame.getLocation().x+mainFrame.getSize().width, mainFrame.getLocation().y);
		swingDialogs[5].setLocation(mainFrame.getLocation().x+mainFrame.getSize().width, mainFrame.getLocation().y+swingDialogs[2].getHeight());
		memViewDialog.setLocation(main.getLocation().x-memViewDialog.getWidth(), main.getLocation().y);
	}

	private void addInputButtonListeners(final boolean isGamepad)
	{
		JButton[] buttons = isGamepad ? this.gamepadButtons : this.inputButtons;
		for(int i = 0; i < buttons.length; i++)
		{
			final int buttonIndex = i;
			final JButton inputButton = buttons[i];

			final Runnable mapInput = new Runnable()
			{
				public void run()
				{
					inputButton.setText(Internationalization.textFor("ui.keymap.waiting", "Waiting..."));

					if(isGamepad)
					{
						// Gamepads work a bit differently from standard Swing
						// inputs in which they're not immediately available
						// or set right at boot, so if the reader is null, just
						// revert back to the prior key state.
						if (FJGUI.gamepadReader != null)
						{
							// Register listener on the gamepad event thread.
							// These must run on the EDT, so we dispatch there.
							FJGUI.gamepadReader.setInputListener(new GamepadReader.GamepadInputListener()
							{
								@Override
								public void onInputDetected(final String inputName, final int inputCode)
								{
									SwingUtilities.invokeLater(new Runnable()
									{
										@Override
										public void run()
										{
											inputButton.setText(inputName);
											gamepadKeycodes[buttonIndex] = inputCode;
											gamepadKeyNames[buttonIndex] = inputName;

											// Processed the key, so remove listener.
											FJGUI.gamepadReader.setInputListener(null);
										}
									});
								}
							});
						}
					}
					else // Keyboard inputs
					{
						KeyListener[] listeners = inputButton.getKeyListeners();
						for (KeyListener l : listeners)
						{
							inputButton.removeKeyListener(l);
						}

						inputButton.addKeyListener(new KeyAdapter()
						{
							public void keyPressed(KeyEvent e)
							{
								inputButton.setText(KeyEvent.getKeyText(e.getKeyCode()));
								/* Save the new key's code into the expected index of InputKeycodes */
								inputKeycodes[buttonIndex] = e.getKeyCode();
							}
						});
					}
				}
			};

			inputButton.addActionListener(new ActionListener()
			{
				@Override
				public void actionPerformed(ActionEvent e)
				{
					mapInput.run();
				}
			});

			/* Only used to restore the last key map if the user doesn't map a new one into the button */
			inputButton.addFocusListener(new FocusAdapter()
			{
				@Override
				public void focusLost(FocusEvent e)
				{
					if (isGamepad && FJGUI.gamepadReader != null)
					{
						FJGUI.gamepadReader.setInputListener(null);
					}

					// If we lost focus while waiting fpr input, revert label
					if (Internationalization.textFor("ui.keymap.waiting", "Waiting...").equals(inputButton.getText()))
					{
						String savedName = isGamepad ? gamepadKeyNames[buttonIndex] : KeyEvent.getKeyText(inputKeycodes[buttonIndex]);
						inputButton.setText((savedName != null && savedName.length() != 0) ? savedName : "");
					}
				}
			});
		}
	}

	private void setActionListeners()
	{
		// Fullscreen is specific to FJGUI.
		fullScreen.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				if (hasLoadedFile()) { FreeJ2ME.app.toggleFullscreen(); }
				else { fullScreen.setSelected(FreeJ2ME.isFullscreen); }
			}
		});

		// Per-App Radio Group Settings.
		bindRadioGroup(dojaVersions, dojaVersionValues, "dojaversion", false, new Runnable()
		{
			public void run() { showRestartDialog(false); }
		});
		bindRadioGroup(rotations, rotationValues, "rotate");
		bindRadioGroup(layoutOptions, layoutValues, "phone");
		bindRadioGroup(backlightOptions, backlightValues, "backlightcolor");
		bindRadioGroup(fpsOptions, fpsValues, "fps");
		bindRadioGroup(fpsHackOptions, fpsHackValues, "fpshack");
		bindRadioGroup(fontOffsets, fontOffsetValues, "fontoffset");
		bindRadioGroup(m3gAntiAliasValues, m3gCommonSettingValues, "m3gantialiasmode");
		bindRadioGroup(m3gBilinearValues, m3gCommonSettingValues, "m3gbilinearmode");
		bindRadioGroup(m3gDitheringValues, m3gCommonSettingValues, "m3gditheringmode");
		bindRadioGroup(m3gPerspCorrValues, m3gCommonSettingValues, "m3gperspcorrmode");
		bindRadioGroup(m3gPerspCorrFactorValues, m3gPFactorSettingValues, "m3gperspcorrsubfactor");
		bindRadioGroup(m3gMipmapValues, m3gMipmapSettingValues, "m3gmipmapmode");

		// ShowFPS is a bit different in which it calls for setShowFPS().
		bindRadioGroup(fpsCounterPos, showFPSValues, "fpsCounterPosition", true, new Runnable()
		{
			public void run()
			{
				for (int i = 0; i < fpsCounterPos.length; i++)
				{
					if (fpsCounterPos[i].isSelected())
					{
						Mobile.getPlatform().setShowFPS(showFPSValues[i]);
						break;
					}
				}
			}
		});
		bindRadioGroup(logLevels, logLevelValues, "logLevel", true, null);

		// Per-App Toggleable settings
		setToggle(noAlphaOnBlankImages, "spdhacknoalpha", true);
		setToggle(noPCMUpsampling, "spdhacknopcmupsample", false);
		setToggle(M3GHalfRes, "spdhackm3ghalfres", false);
		setToggle(M3GDisableFog, "m3gdisablefog", false);
		setToggle(MCV3HalfRes, "spdhackmcv3halfres", false);
		setToggle(MCV3NoLighting, "spdhackmcv3nolighting", true);
		setToggle(MCV3PerspectiveCorrection, "mcv3perspcorrmode", false);
		setToggle(fantasyZoneFix, "compatfantasyzonefix", true);
		setToggle(transToOriginOnReset, "compattranstooriginonreset", false);
		setToggle(immediateRepaints, "compatimmediaterepaints", true);
		setToggle(repaintOnSetCurrent, "compatrepaintonsetcurrent", true);
		setToggle(doNotTranslateDrawRGB, "compatnotranslatedrawrgb", true);
		setToggle(overridePlatChecks, "compatoverrideplatchecks", true);
		setToggle(siemensFriendlyDrawing, "compatsiemensfriendlydrawing", true);
		setToggle(ignoreVolumeChanges, "compatignorevolumechanges", false);
		setToggle(MCV3HorFovFix, "compatmcv3horizfovfix", false);
		setToggle(nightbikefix, "compatNightBikeFix", true);
		setToggle(makeFieldsVolatile, "compatMakeFieldsVolatile", true);
		setToggle(unsyncMethods, "compatUnsyncMethods", true);

		// Special System Toggleable Settings. No use trying to commonize those
		// in a "setSysToggle" since they are only two.
		useCustomMidi.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				config.updateSysSetting("soundfont", useCustomMidi.isSelected() ? "Custom" : "Default");
				hasPendingChange = true;
			}
		});

		useCustomFont.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				config.updateSysSetting("textfont", useCustomFont.isSelected() ? "Custom" : "Default");
				hasPendingChange = true;
				showRestartDialog(false);
			}
		});

		// System toggleable settings.
		bindRadioGroup(exclusiveSynths, excSynthValues, "numsynths", true, new Runnable()
		{
			public void run() { showRestartDialog(false); }
		});
		bindRadioGroup(languageOptions, languageValues, "lang", true, new Runnable()
		{
			// Language can be set before a jar loads, so force a restart dialog to show up
			// after the GUI is ready
			public void run() { showRestartDialog(guiReady); }
		});
		setSysToggle(enableAudio, "sound");
		setSysToggle(enableNetworking, "networking");
		setSysToggle(deleteTemporaryKJXFiles, "deleteTempKJXFiles");
		setSysToggle(dumpAudioData, "dumpAudioStreams");
		setSysToggle(dumpGraphicsData, "dumpGraphicsObjects");
		setSysToggle(M3GUntextured, "M3GUntextured");
		setSysToggle(M3GWireframe, "M3GWireframe");
		setSysToggle(MCV3ShowHeapUsage, "MCV3ShowHeapUsage");
		setSysToggle(MCV3ShowTimeMetrics, "MCV3ShowTimeMetrics");

		// Debug Windows are exclusive to FJGUI.
		showDebugWindows.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				boolean show = showDebugWindows.isSelected();
				if (show)
				{ 
					updateDialogLocations(main);
					swingDialogs[2].setVisible(show);
					swingDialogs[5].setVisible(show);
				}
				else
				{ 
					swingDialogs[2].dispose();
					swingDialogs[5].dispose();
				}
			}
		});

		// Object Memory Viewer is also FJGUI-only
		viewObjectsInMemory.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				boolean show = viewObjectsInMemory.isSelected();
				if (show)
				{ 
					memViewDialog.refreshData();

					updateDialogLocations(main);
					memViewDialog.setVisible(true);
				}
				else { memViewDialog.dispose(); }
			}
		});
	}

	private void setToggle(final AbstractButton checkbox, final String settingKey, final boolean requiresRestart)
	{
		checkbox.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				// Only act when selected or deselected (prevents double executions)
				boolean selected = checkbox.isSelected();
				config.updateSetting(settingKey, selected ? "on" : "off");
				hasPendingChange = true;
				if (requiresRestart) { showRestartDialog(false); }
			}
		});
	}

	private void setSysToggle(final JCheckBoxMenuItem checkbox, final String sysSettingKey)
	{
		checkbox.addItemListener(new ItemListener()
		{
			public void itemStateChanged(ItemEvent e)
			{
				boolean state = checkbox.isSelected();
				config.updateSysSetting(sysSettingKey, state ? "on" : "off");

				if (sysSettingKey.equals("deleteTempKJXFiles"))        { Mobile.deleteTemporaryKJXFiles = state; }
				else if (sysSettingKey.equals("dumpAudioStreams"))     { Mobile.dumpAudioStreams = state; }
				else if (sysSettingKey.equals("dumpGraphicsObjects"))  { Mobile.dumpGraphicsObjects = state; }
				else if (sysSettingKey.equals("M3GUntextured"))        { Mobile.M3GRenderUntexturedPolygons = state; }
				else if (sysSettingKey.equals("M3GWireframe"))         { Mobile.M3GRenderWireframe = state; }
				else if (sysSettingKey.equals("MCV3ShowHeapUsage"))    { Mobile.MCV3ShowHeapUsage = state; }
				else if (sysSettingKey.equals("MCV3ShowTimeMetrics"))  { Mobile.MCV3ShowTimeMetrics = state; }
				else if (sysSettingKey.equals("networking"))
				{
					Mobile.enableNetworking = state;
					javax.bluetooth.impls.NetworkTransport.restartWan();
				}
			}
		});
	}

	private void bindRadioGroup(final JCheckBoxMenuItem[] options, final String[] values, final String settingKey, final boolean isSysSetting, final Runnable onChange)
	{
		ButtonGroup group = new ButtonGroup();

		for (int i = 0; i < options.length; i++)
		{
			final int index = i;
			group.add(options[index]);
			options[index].addItemListener(new ItemListener()
			{
				public void itemStateChanged(ItemEvent e)
				{
					// Swing fires events for DESELECTED and SELECTED.
					// Process ONLY when an option becomes SELECTED.
					if (e.getStateChange() == ItemEvent.SELECTED)
					{
						try
						{
							if (isSysSetting) { config.updateSysSetting(settingKey, values[index]); }
							else { config.updateSetting(settingKey, values[index]); }
						}
						catch (Exception ex) { } // Exceptions only happen if a jar hasn't loaded, and don't matter.

						hasPendingChange = true;
						if (onChange != null) { onChange.run(); }
					}
				}
			});
		}
	}

	private void bindRadioGroup(JCheckBoxMenuItem[] options, String[] values, String settingKey)
	{
		bindRadioGroup(options, values, settingKey, false, null);
	}

	@SuppressWarnings("unchecked")
	private void buildMenuBar()
	{
		closeMenuItem.setEnabled(false);
		bgFgMenuItem.setEnabled(false);
		restartMenuItem.setEnabled(false);
		pauseRes.setEnabled(false);
		scrShot.setEnabled(false);
		saveManagerMenu.setEnabled(true); // This is only usable with no app loaded.

		//add menu items to menus
		fileMenu.add(openMenuItem);
		fileMenu.add(openSpMenuItem);
		fileMenu.add(recentMenu);
		updateRecentMenu();
		fileMenu.addSeparator();
		fileMenu.add(restartMenuItem);
		fileMenu.add(closeMenuItem);
		fileMenu.add(scrShot);
		fileMenu.add(pauseRes);
		fileMenu.add(bgFgMenuItem);
		fileMenu.addSeparator();
		fileMenu.add(netplayMenu);
		fileMenu.add(saveManagerMenu);
		fileMenu.add(showPlayer);
		fileMenu.addSeparator();
		fileMenu.add(aboutMenuItem);
		fileMenu.add(exitMenuItem);

		optionMenu.add(enableAudio);
		optionMenu.add(enableNetworking);
		optionMenu.add(useCustomMidi);
		optionMenu.add(useCustomFont);
		optionMenu.add(fullScreen);
		optionMenu.addSeparator();
		optionMenu.add(mapInputs);
		optionMenu.add(resChangeMenuItem);
		optionMenu.add(compatSettingsMenu);
		optionMenu.addSeparator();
		optionMenu.add(numExclusiveSynths);
		optionMenu.add(phoneType);
		optionMenu.add(doJaVersion);
		optionMenu.add(screenRotation);
		optionMenu.add(backlightColor);
		optionMenu.add(fpsCap);
		optionMenu.add(unlockFPSHack);
		optionMenu.add(fontOffset);
		optionMenu.add(MCV3Settings);
		optionMenu.add(M3GSettings);
		optionMenu.add(speedHackMenu);
		optionMenu.addSeparator();
		optionMenu.add(languageMenu);
		for (int i = 0; i < languageOptions.length; i++) { languageMenu.add(languageOptions[i]); }

		MCV3Settings.add(MCV3HalfRes);
		MCV3Settings.add(MCV3NoLighting);
		MCV3Settings.add(MCV3PerspectiveCorrection);

		for(int i = 0; i < m3gAntiAliasValues.length; i++) { m3gAAMenu.add(m3gAntiAliasValues[i]); }
		M3GSettings.add(m3gAAMenu);

		for(int i = 0; i < m3gBilinearValues.length; i++) { m3gBilinearMenu.add(m3gBilinearValues[i]); }
		M3GSettings.add(m3gBilinearMenu);

		for(int i = 0; i < m3gDitheringValues.length; i++) { m3gDitheringMenu.add(m3gDitheringValues[i]); }
		M3GSettings.add(m3gDitheringMenu);

		for(int i = 0; i < m3gPerspCorrValues.length; i++) { m3gPerspCorrMenu.add(m3gPerspCorrValues[i]); }
		M3GSettings.add(m3gPerspCorrMenu);

		for(int i = 0; i < m3gPerspCorrFactorValues.length; i++) { m3gPerspCorrFactMenu.add(m3gPerspCorrFactorValues[i]); }
		M3GSettings.add(m3gPerspCorrFactMenu);

		for(int i = 0; i < m3gMipmapValues.length; i++) { m3gMipmapMenu.add(m3gMipmapValues[i]); }
		M3GSettings.add(m3gMipmapMenu);

		M3GSettings.add(M3GHalfRes);
		M3GSettings.add(M3GDisableFog);

		// These only get enabled once a game is loaded.
		fullScreen.setEnabled(false);
		resChangeMenuItem.setEnabled(false);
		compatSettingsMenu.setEnabled(false);
		phoneType.setEnabled(false);
		doJaVersion.setEnabled(false);
		screenRotation.setEnabled(false);
		backlightColor.setEnabled(false);
		fpsCap.setEnabled(false);
		unlockFPSHack.setEnabled(false);
		fontOffset.setEnabled(false);
		MCV3Settings.setEnabled(false);
		M3GSettings.setEnabled(false);
		speedHackMenu.setEnabled(false);

		debugMenu.add(deleteTemporaryKJXFiles);
		debugMenu.add(dumpAudioData);
		debugMenu.add(dumpGraphicsData);
		debugMenu.add(showDebugWindows);
		debugMenu.add(viewObjectsInMemory);
		debugMenu.addSeparator();
		debugMenu.add(showFPS);
		debugMenu.add(logLevel);
		debugMenu.add(M3GDebug);
		debugMenu.add(MCV3Debug);

		deleteTemporaryKJXFiles.setSelected(true);

		// Internally log levels are ordered in decreasing verbosity level
		// But UI is ordered by increasing verbosity.
		logLevel.add(logLevels[0]);
		for(int i = logLevels.length-1; i > 0; i--) { logLevel.add(logLevels[i]); }

		M3GDebug.add(M3GUntextured);
		M3GDebug.add(M3GWireframe);

		MCV3Debug.add(MCV3ShowHeapUsage);
		MCV3Debug.add(MCV3ShowTimeMetrics);

		for(int i = 0; i < exclusiveSynths.length; i++) { numExclusiveSynths.add(exclusiveSynths[i]); }
		for(int i = 0; i < dojaVersions.length; i++) { doJaVersion.add(dojaVersions[i]); }
		for(int i = 0; i < rotations.length; i++) { screenRotation.add(rotations[i]); }
		for(int i = 0; i < layoutOptions.length; i++) { phoneType.add(layoutOptions[i]); }
		for(int i = 0; i < backlightOptions.length; i++) { backlightColor.add(backlightOptions[i]); }
		for(int i = 0; i < fpsOptions.length; i++) { fpsCap.add(fpsOptions[i]); }
		for(int i = 0; i < fpsHackOptions.length; i++) { unlockFPSHack.add(fpsHackOptions[i]); }
		for(int i = 0; i < fpsCounterPos.length; i++) { showFPS.add(fpsCounterPos[i]); }
		for(int i = 0; i < fontOffsets.length; i++) { fontOffset.add(fontOffsets[i]); }

		speedHackMenu.add(noAlphaOnBlankImages);
		speedHackMenu.add(noPCMUpsampling);

		// add all menus to menubar
		menuBar.add(fileMenu);
		menuBar.add(optionMenu);
		menuBar.add(debugMenu);
		this.updateSysOptions();
		guiReady = true;
	}

	// Each compatibility setting is a card containing name and description
	// for better readability.
	private JPanel createSettingCard(final AbstractButton checkBox, String title, String description)
	{
		final JPanel card = new JPanel(new BorderLayout(3, 0));

		// Checkboxes themselves are not interactible, we have the whole card
		// act as the checkbox for better UX.
		checkBox.setText("");
		checkBox.setOpaque(false);
		checkBox.setEnabled(false);

		// Forward mouse events from the checkbox directly to the card ifself
		checkBox.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				card.dispatchEvent(SwingUtilities.convertMouseEvent(checkBox, e, card));
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				card.dispatchEvent(SwingUtilities.convertMouseEvent(checkBox, e, card));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				card.dispatchEvent(SwingUtilities.convertMouseEvent(checkBox, e, card));
			}
		});

		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createEtchedBorder(),
			BorderFactory.createEmptyBorder(3, 3, 3, 3)
		));

		// Allow clicking the entire card panel to toggle the checkbox, so that
		// users don't need to aim for the potentially minuscule checkbox.
		card.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				checkBox.setSelected(!checkBox.isSelected());
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				card.setBackground(new Color(225, 230, 240));
				card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				// Reset to default card color, and mouse cursor
				card.setBackground(UIManager.getColor("Panel.background"));
				card.setCursor(Cursor.getDefaultCursor());
			}
		});

		JPanel textPanel = new JPanel();
		textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
		textPanel.setOpaque(false);

		JLabel titleLabel = new JLabel(wrapLabel(title, 260));
		titleLabel.setFont(new Font("Dialog", Font.BOLD, 12));

		JLabel descLabel = new JLabel(wrapLabel(description, 260));
		descLabel.setFont(new Font("Dialog", Font.BOLD, 10));
		descLabel.setForeground(Color.GRAY);

		textPanel.add(titleLabel);
		textPanel.add(Box.createVerticalStrut(5));
		textPanel.add(descLabel);

		card.add(checkBox, BorderLayout.WEST);
		card.add(textPanel, BorderLayout.CENTER);

		return card;
	}

	// Resolutions are also now cards. We even separate them by aspect ratio!
	private JPanel createResolutionCard(String title, ArrayList<String> resolutions)
	{
		JPanel card = new JPanel(new BorderLayout(0, 6));
		card.setBorder(BorderFactory.createTitledBorder(
			BorderFactory.createEtchedBorder(),
			title,
			TitledBorder.CENTER, // Text is centered
			TitledBorder.TOP
		));

		// We have too many resolutions, so we further split each category like
		// "portrait" into  a 2-column grid.
		JPanel buttonGrid = new JPanel(new GridLayout(0, 2, 4, 4));

		for (int i = 0; i < resolutions.size(); i++)
		{
			final String res = resolutions.get(i);
			final JButton btn = new JButton(res);
			flattenButton(btn);
			btn.setFocusable(false);
			btn.setMargin(new Insets(3, 1, 3, 1));
			btn.setFont(new Font("Dialog", Font.BOLD, 11));

			btn.addActionListener(new ActionListener()
			{
				@Override
				public void actionPerformed(ActionEvent e)
				{
					// Set resolution and close dialog instantly
					swingDialogs[0].dispose();
					String[] res = btn.getText().split("x");

					// Only set resolution if it actually changed.
					if(Integer.parseInt(res[0]) != Mobile.lcdWidth ||
						Integer.parseInt(res[1]) != Mobile.lcdHeight)
					{
						config.updateDisplaySize(Integer.parseInt(res[0]),
							Integer.parseInt(res[1]));
						hasPendingChange = true;

						showRestartDialog(false);
					}
				}
			});
			buttonGrid.add(btn);
		}

		// Align to top of card to prevent vertical stretching
		JPanel topAlign = new JPanel(new BorderLayout());
		topAlign.add(buttonGrid, BorderLayout.NORTH);

		card.add(topAlign, BorderLayout.CENTER);
		return card;
	}

	// We use a grid of 3 horizontal slots for resolutions, based on aspect...
	// so this helps us sort those out without needing to manually separate
	// them up top.
	private ArrayList<String> filterResolutions(int mode)
	{
		ArrayList<String> list = new ArrayList<String>();
		for (int i = 0; i < supportedResolutions.length; i++)
		{
			String res = supportedResolutions[i];
			String[] parts = res.split("x");
			int w = Integer.parseInt(parts[0]);
			int h = Integer.parseInt(parts[1]);

			if (mode == SQUARE && w == h) { list.add(res); }
			else if (mode == PORTRAIT && w < h) { list.add(res); }
			else if (mode == LANDSCAPE && w > h) { list.add(res); }
		}
		return list;
	}

	public void updateOptions()
	{
		// These are special checkbox cases that don't use a config on/off
		fullScreen.setSelected(FreeJ2ME.isFullscreen);
		useCustomMidi.setSelected("Custom".equals(config.sysSettings.get("soundfont")));
		useCustomFont.setSelected("Custom".equals(config.sysSettings.get("textfont")));

		// Per-App RadioGroup Settings
		updateRadioGroup(dojaVersions, dojaVersionValues, "dojaversion", false);
		updateRadioGroup(rotations, rotationValues, "rotate", false);
		updateRadioGroup(fpsOptions, fpsValues, "fps", false);
		updateRadioGroup(fpsHackOptions, fpsHackValues, "fpshack", false);
		updateRadioGroup(fontOffsets, fontOffsetValues, "fontoffset", false);
		updateRadioGroup(layoutOptions, layoutValues, "phone", false);
		updateRadioGroup(backlightOptions, backlightValues, "backlightcolor", false);
		updateRadioGroup(m3gAntiAliasValues, m3gCommonSettingValues, "m3gantialiasmode", false);
		updateRadioGroup(m3gBilinearValues, m3gCommonSettingValues, "m3gbilinearmode", false);
		updateRadioGroup(m3gDitheringValues, m3gCommonSettingValues, "m3gditheringmode", false);
		updateRadioGroup(m3gPerspCorrValues, m3gCommonSettingValues, "m3gperspcorrmode", false);
		updateRadioGroup(m3gMipmapValues, m3gMipmapSettingValues, "m3gmipmapmode", false);
		updateRadioGroup(m3gPerspCorrFactorValues, m3gPFactorSettingValues, "m3gperspcorrsubfactor", false);

		// Standard Per-App Toggleable Settings
		updateToggle(M3GHalfRes, "spdhackm3ghalfres");
		updateToggle(M3GDisableFog, "m3gdisablefog");
		updateToggle(noAlphaOnBlankImages, "spdhacknoalpha");
		updateToggle(noPCMUpsampling, "spdhacknopcmupsample");
		updateToggle(MCV3HalfRes, "spdhackmcv3halfres");
		updateToggle(MCV3NoLighting, "spdhackmcv3nolighting");
		updateToggle(MCV3PerspectiveCorrection, "mcv3perspcorrmode");
		updateToggle(fantasyZoneFix, "compatfantasyzonefix");
		updateToggle(transToOriginOnReset, "compattranstooriginonreset");
		updateToggle(immediateRepaints, "compatimmediaterepaints");
		updateToggle(repaintOnSetCurrent, "compatrepaintonsetcurrent");
		updateToggle(doNotTranslateDrawRGB, "compatnotranslatedrawrgb");
		updateToggle(overridePlatChecks, "compatoverrideplatchecks");
		updateToggle(siemensFriendlyDrawing, "compatsiemensfriendlydrawing");
		updateToggle(ignoreVolumeChanges, "compatignorevolumechanges");
		updateToggle(MCV3HorFovFix, "compatmcv3horizfovfix");
		updateToggle(nightbikefix, "compatNightBikeFix");
		updateToggle(makeFieldsVolatile, "compatMakeFieldsVolatile");
		updateToggle(unsyncMethods, "compatUnsyncMethods");

		updateSysOptions();

		firstLoad = false;
	}

	private void updateSysOptions()
	{
		// Sys Settings
		updateRadioGroup(logLevels, logLevelValues, "logLevel", true);
		updateRadioGroup(exclusiveSynths, excSynthValues, "numsynths", true);
		updateRadioGroup(fpsCounterPos, showFPSValues, "fpsCounterPosition", true);
		updateRadioGroup(languageOptions, languageValues, "lang", true);
		updateSysToggle(enableAudio, "sound");
		updateSysToggle(enableNetworking, "networking");
		updateSysToggle(dumpGraphicsData, "dumpGraphicsObjects");
		updateSysToggle(dumpAudioData, "dumpAudioStreams");
		updateSysToggle(M3GWireframe, "M3GWireframe");
		updateSysToggle(M3GUntextured, "M3GUntextured");
		updateSysToggle(MCV3ShowHeapUsage, "MCV3ShowHeapUsage");
		updateSysToggle(MCV3ShowTimeMetrics, "MCV3ShowTimeMetrics");
		updateSysToggle(deleteTemporaryKJXFiles, "deleteTempKJXFiles");

		// Sync AWT Keycodes
		System.arraycopy(Config.inputKeycodes, 0, inputKeycodes, 0, Config.inputKeycodes.length);
		System.arraycopy(Config.gamepadKeycodes, 0, gamepadKeycodes, 0, Config.gamepadKeycodes.length);
		System.arraycopy(Config.gamepadKeyNames, 0, gamepadKeyNames, 0, Config.gamepadKeyNames.length);
		for (int i = 0; i < inputButtons.length; i++)
		{
			inputButtons[i].setText(KeyEvent.getKeyText(inputKeycodes[i]));
			gamepadButtons[i].setText(gamepadKeyNames[i]);
		}
	}

	private void updateRecentMenu()
	{
		recentMenu.removeAll();

		for (int i = 0; i < config.recentApps.size(); i++)
		{
			String path = config.recentApps.elementAt(i);
			File file = loadRecentFile(path);

			if (file == null || !file.isFile()) { continue; }

			JMenuItem item = new JMenuItem(file.getName());
			item.setToolTipText(path);
			item.setActionCommand("Recent");
			item.putClientProperty("recentPath", path);
			item.addActionListener(menuItemListener);
			recentMenu.add(item);
		}

		recentMenu.setEnabled(recentMenu.getItemCount() > 0);
		if (recentMenu.getItemCount() == 0) { return; }

		recentMenu.addSeparator();

		JMenuItem clear = new JMenuItem(Internationalization.textFor("ui.menu.file.recent.clear", "Clear List"));
		clear.setActionCommand("ClearRecent");
		clear.addActionListener(menuItemListener);
		recentMenu.add(clear);
	}

	private static File loadRecentFile(String path)
	{
		try
		{
			java.net.URI uri = new java.net.URI(path);
			if (uri.getScheme() != null) { return new File(uri); }
		}
		catch (Exception e) { }

		return new File(path);
	}

	/** Remembers an app in File > Open Recent. */
	private void addAsRecent(String path)
	{
		if (config == null || path == null) { return; }

		config.addRecentApp(path);
		updateRecentMenu();
	}

	private void updateRadioGroup(JCheckBoxMenuItem[] options, String[] values, String settingKey, boolean isSysSetting)
	{
		String currentValue = isSysSetting ? config.sysSettings.get(settingKey) : config.settings.get(settingKey);
		for (int i = 0; i < options.length; i++)
		{
			options[i].setSelected(values[i].equals(currentValue));
		}
	}

	private void updateToggle(AbstractButton checkbox, String settingKey)
	{
		checkbox.setSelected("on".equals(config.settings.get(settingKey)));
	}

	private void updateSysToggle(JCheckBoxMenuItem checkbox, String sysSettingKey)
	{
		checkbox.setSelected("on".equals(config.sysSettings.get(sysSettingKey)));
	}

	class UIListener implements ActionListener
	{
		FJGUI gui = null;

		public UIListener(FJGUI gui) { this.gui = gui; }

		public void actionPerformed(ActionEvent a)
		{
			String command = a.getActionCommand();
			if (command.equals("Open"))
			{
				File file = selectFile(Internationalization.textFor("ui.menu.file.open", "Open JAR / JAD / KJX / MSD File"), new String[]{".jar", ".jad", ".kjx", ".msd"}, "Main File Loading was cancelled");
				if (file != null)
				{
					jarfile = file.toURI().toString();
					if (!hasLoadedFile()) {
						loadJarFile(jarfile);
					} else {
						Mobile.getPlatform().fileName = jarfile;
						addAsRecent(jarfile);
						showRestartDialog(false);
					}
				}
			}
			else if (command.equals("Recent"))
			{
				String path = (String)((JComponent)a.getSource()).getClientProperty("recentPath");
				if (path == null) { return; }

				jarfile = path;

				if (!hasLoadedFile()) { loadJarFile(jarfile); }
				else
				{
					Mobile.getPlatform().fileName = jarfile;
					addAsRecent(jarfile);
					showRestartDialog(false);
				}
			}
			else if (command.equals("ClearRecent"))
			{
				config.clearRecentApps();
				updateRecentMenu();
			}
			else if (command.equals("OpenSp"))
			{
				File file = selectFile(Internationalization.textFor("ui.menu.file.opendoja", "Open DoJa SP / SP0 File"), new String[]{".sp", ".sp0"}, "SP/SP0 Loading was cancelled");
				if (file != null)
				{
					spfile = file.toURI().toString();
					Mobile.getPlatform().spFileName = spfile;
					if (hasLoadedFile()) {
						showRestartDialog(false);
					}
				}
			}
			else if(command.equals("Close")) { FreeJ2ME.closeApp(); }
			else if(command.equals("Screenshot")) { ScreenShot.takeScreenshot(false); }
			else if(command.equals("PauseResume")) { MobilePlatform.pauseResumeApp(); }
			else if(command.equals("MoveBGFG")) { MobilePlatform.hideRestoreApp(); }
			else if(command.equals("Exit")) { System.exit(0); }
			else if(command.equals("AboutMenu")) { swingDialogs[1].setLocationRelativeTo(main); swingDialogs[1].setVisible(true); }
			else if(command.equals("CloseAboutMenu")) { swingDialogs[1].dispose(); }
			else if(command.equals("CloseCompat")) { swingDialogs[6].dispose(); }
			else if(command.equals("Netplay"))
			{
				NetplayDialog dialog = new NetplayDialog(main, netplayMenu.getText(), config);
				dialog.pack();
				dialog.setLocationRelativeTo(main);
				dialog.setVisible(true);
				dialog.refreshPeers();
			}
			else if(command.equals("SaveManager"))
			{
				SaveManagerDialog dialog = new SaveManagerDialog(main, new File(Mobile.getPlatform().dataPath, "rms"));
				dialog.pack();
				dialog.setLocationRelativeTo(main);
				dialog.setVisible(true);
			}
			else if(command.equals("ChangeResolution"))
			{
				// Highlight the resolution currently in use.
				String currentRes = Mobile.lcdWidth + "x" + Mobile.lcdHeight;
				JButton dummy = new JButton();
				Color defaultBg = dummy.getBackground();
				Color defaultFg = dummy.getForeground();

				ArrayList<Component> components = new ArrayList<Component>();
				components.add(swingDialogs[0]);

				for (int i = 0; i < components.size(); i++)
				{
					Component comp = components.get(i);
					if (comp instanceof JButton)
					{
						JButton btn = (JButton) comp;
						String text = btn.getText();
						if (text != null && text.contains("x"))
						{
							boolean isActive = text.equalsIgnoreCase(currentRes);
							btn.setBackground(isActive ? new Color(50, 130, 220) : defaultBg);
							btn.setForeground(isActive ? Color.WHITE : defaultFg);
						}
					}
					else if (comp instanceof Container)
					{
						for (Component child : ((Container) comp).getComponents())
						{
							components.add(child);
						}
					}
				}

				// Then show the dialog.
				swingDialogs[0].setLocationRelativeTo(main);
				swingDialogs[0].setVisible(true);
			}
			else if(command.equals("RestartNow")) { Mobile.restartApp(); }
			else if(command.equals("RestartLater")) { swingDialogs[3].dispose();}
			else if(command.equals("MapInputs")) { swingDialogs[4].setVisible(true); }
			else if(command.equals("CompatSettings")) { swingDialogs[6].setLocationRelativeTo(main); swingDialogs[6].setVisible(true); }
			else if(command.equals("ApplyInputs"))
			{
				System.arraycopy(inputKeycodes, 0, Config.inputKeycodes, 0, inputKeycodes.length);
				System.arraycopy(gamepadKeycodes, 0, Config.gamepadKeycodes, 0, gamepadKeycodes.length);
				System.arraycopy(gamepadKeyNames, 0, Config.gamepadKeyNames, 0, gamepadKeyNames.length);
				config.updateAWTInputs();
				swingDialogs[4].dispose();
			}
			else if(command.equals("CancelInputs")) { swingDialogs[4].dispose(); }
			else if(command.equals("ToggleInputLayout"))
			{
				if (Internationalization.textFor("ui.btn.keyboard", "Keyboard").equals(swingButtons[6].getText()))
				{
					inputLayout.show(inputPanel, "GAMEPAD");
					swingButtons[6].setText(Internationalization.textFor("ui.keymap.gamepad", "Gamepad"));
				}
				else
				{
					inputLayout.show(inputPanel, "KEYBOARD");
					swingButtons[6].setText(Internationalization.textFor("ui.btn.keyboard", "Keyboard"));
				}
			}
			else if(command.equals("RefreshGamepads"))
			{
				ArrayList<String> availableDevices = GamepadReader.getAvailableDevices();

				// If this passes, we have a reader for this platform.
				if (availableDevices != null)
				{
					String firstDevice = availableDevices.get(0);

					// Instant OS-agnostic reader instantiation to resolve the human-readable name
					String os = System.getProperty("os.name").toLowerCase();

					// We already have a reader running? Stop it before creating another
					if (FJGUI.gamepadThread != null && FJGUI.gamepadThread.isAlive())
					{
						if (FJGUI.gamepadReader != null)
						{
							FJGUI.gamepadReader.stop();
							FJGUI.gamepadReader = null;
						}

						FJGUI.gamepadThread.interrupt();

						// Wait for the thread a bit, so it can end normally.
						try { FJGUI.gamepadThread.join(100); }
						catch (InterruptedException e)  { Thread.currentThread().interrupt(); }
						FJGUI.gamepadThread = null;
					}

					if (os.contains("linux")) { FJGUI.gamepadReader = new LinuxGamepadReader(firstDevice, gui); }
					else if (os.contains("win")) { FJGUI.gamepadReader = new WindowsGamepadReader(firstDevice, gui); }
					else if (os.contains("mac")) { FJGUI.gamepadReader = new MacGamepadReader(firstDevice, gui); }

					gamepadName.setText(Internationalization.textFor("ui.keymap.pad", "Pad:") + " " + FJGUI.gamepadReader.getDeviceName());

					// Process gamepad inputs on a separate thread.
					FJGUI.gamepadThread = new Thread(FJGUI.gamepadReader, "GamepadThread");
					FJGUI.gamepadThread.setDaemon(true);
					FJGUI.gamepadThread.start();
				}
				else
				{
					// We already have a reader running? Stop it before creating another
					if (FJGUI.gamepadThread != null && FJGUI.gamepadThread.isAlive())
					{
						if (FJGUI.gamepadReader != null)
						{
							FJGUI.gamepadReader.stop();
							FJGUI.gamepadReader = null;
						}

						FJGUI.gamepadThread.interrupt();

						// Wait for the thread a bit, so it can end normally.
						try { FJGUI.gamepadThread.join(100); }
						catch (InterruptedException e)  { Thread.currentThread().interrupt(); }
						FJGUI.gamepadThread = null;
					}
					gamepadName.setText(Internationalization.textFor("ui.keymap.padnone", "Pad: None"));
				}
			}
			else if(command.equals("ShowPlayer"))
			{
				// Create FreeJ2MEPlayer JDialog instance and show it;
				FreeJ2MEPlayer playerDialog = new FreeJ2MEPlayer(main);
				playerDialog.setLocationRelativeTo(main);
				playerDialog.setVisible(true);
			}
		}
	}

	private File selectFile(String title, final String[] allowedExtensions,
		String cancelLogMessage)
	{
		FileDialog filePicker = new FileDialog(main, title, FileDialog.LOAD);

		// Set the extension filter on the filePicker dialog.
		filePicker.setFilenameFilter(new FilenameFilter()
		{
			@Override
			public boolean accept(File dir, String name)
			{
				String lowerName = name.toLowerCase();
				for (String ext : allowedExtensions)
				{
					if (lowerName.endsWith(ext)) { return true; }
				}
				return false;
			}
		});

		filePicker.setVisible(true);

		String filename = filePicker.getFile();
		if (filename == null)
		{
			Mobile.log(Mobile.LOG_DEBUG, FJGUI.class.getName() + ": Loading canceled: " + cancelLogMessage);
			return null;
		}

		try
		{
			File selectedFile = new File(filePicker.getDirectory(), filename);

			String lowerName = selectedFile.getName().toLowerCase();
			boolean isValid = false;
			for (String ext : allowedExtensions)
			{
				if (lowerName.endsWith(ext)) { return selectedFile; }
			}
			Mobile.log(Mobile.LOG_DEBUG, FJGUI.class.getName() + ": Invalid file type selected: " + filename);
		}
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_DEBUG, FJGUI.class.getName() + ": Load error: " + e.getMessage());
		}

		return null;
	}

	public void loadJarFile(String jarpath)
	{
		jarfile = jarpath;
		fileLoaded = true;
		addAsRecent(jarpath);
		firstLoad = true;

		// File menu visibility changes
		closeMenuItem.setEnabled(true);
		bgFgMenuItem.setEnabled(true);
		restartMenuItem.setEnabled(true);
		pauseRes.setEnabled(true);
		scrShot.setEnabled(true);
		// Save manager needs to be disabled. Since a loaded suite keeps its records in memory,
		// modifying those in the manager has a risk, so just disable the feature outright.
		saveManagerMenu.setEnabled(false);

		// Option menu visibility changes
		fullScreen.setEnabled(true);
		resChangeMenuItem.setEnabled(true);
		compatSettingsMenu.setEnabled(true);
		phoneType.setEnabled(true);
		doJaVersion.setEnabled(true);
		screenRotation.setEnabled(true);
		backlightColor.setEnabled(true);
		fpsCap.setEnabled(true);
		unlockFPSHack.setEnabled(true);
		fontOffset.setEnabled(true);
		MCV3Settings.setEnabled(true);
		M3GSettings.setEnabled(true);
		speedHackMenu.setEnabled(true);

		main.setResizable(true);
	}

	public JMenuBar getJMenuBar() { return menuBar; }

	public boolean hasChanged() { return hasPendingChange; }

	public void clearChanged()
	{
		allowRestartDialog = true;
		hasPendingChange = false;
	}

	public boolean hasLoadedFile() { return fileLoaded; }

	public void setMainFrame(JFrame mainFrame)
	{
		main = mainFrame;
		// So that the console window and memory stats follow the main window around
		main.addComponentListener(new ComponentAdapter()
		{
			public void componentMoved(ComponentEvent e) { updateDialogLocations(main); }
			public void componentResized(ComponentEvent e) { updateDialogLocations(main); }
		});

		main.setResizable(false);
	}

	public String getJarPath() { return jarfile; }

	public void setJarPath(String jarpath) { jarfile = jarpath; }

	public boolean hasJustLoaded() { return firstLoad; }

	public void showRestartDialog(boolean force)
	{
		// If we're still in the init stage, ignore changes that call this up.
		if(!this.allowRestartDialog && !force) { return; }
		SwingUtilities.invokeLater(new Runnable()
		{
			public void run()
			{
				if(swingDialogs[3].isVisible())
				{
					swingDialogs[3].toFront();
					return;
				}
				swingDialogs[3].setLocationRelativeTo(main);
				swingDialogs[3].setAlwaysOnTop(true);
				swingDialogs[3].setVisible(true);
			}
		});
	}

	public void updateDialogs()
	{
		try
		{
			// Read only new incoming lines from the stream, that way, we can
			// just append new text rather than calling upon setText() to nuke
			// any currently selected text.
			StringBuilder newLines = new StringBuilder();
			String line;
			while ((line = logReader.readLine()) != null)
			{
				newLines.append(line).append("\n");
			}

			// Only update the UI if there are actual new log messages, improves
			// performance a bit.
			if (newLines.length() > 0)
			{
				// Make sure the selection and caret are kept track of
				int selStart = logArea.getSelectionStart();
				int selEnd = logArea.getSelectionEnd();
				boolean hasSelection = (selStart != selEnd);

				logArea.append(newLines.toString());

				if (hasSelection)
				{
					logArea.setSelectionStart(selStart);
					logArea.setSelectionEnd(selEnd);
				}
				else { logArea.setCaretPosition(logArea.getDocument().getLength()); }
			}
		}
		catch (Exception e) { logArea.append("Error reading log file: " + e.getMessage() + "\n"); }

		memArea.setText(String.format(Internationalization.textFor("ui.memstat.text", "Total Mem: %d KB\nFree Mem : %d KB\nUsed Mem : %d KB\nMax Mem  : %d KB"),
			new Object[]
			{
				Long.valueOf(Runtime.getRuntime().totalMemory() / 1024),
				Long.valueOf(Runtime.getRuntime().freeMemory() / 1024),
				Long.valueOf((Runtime.getRuntime().totalMemory() / 1024) - (Runtime.getRuntime().freeMemory() / 1024)),
				Long.valueOf(Runtime.getRuntime().maxMemory() / 1024)
			}));
	}

	public void bringDialogsToFront()
	{
		boolean prevFocusable;
		for (JDialog dialog : swingDialogs)
		{
			prevFocusable = dialog.getFocusableWindowState();
			dialog.setFocusableWindowState(false);
			dialog.toFront();
			dialog.setFocusableWindowState(prevFocusable);
		}
		
		prevFocusable = memViewDialog.getFocusableWindowState();
		memViewDialog.setFocusableWindowState(false);
		memViewDialog.toFront();
		memViewDialog.setFocusableWindowState(prevFocusable);
	}


	// Some minimal "scalable UI" methods. Bit of a mess since i didn't built
	// this thinking about internationalization (or thinking AWT would become
	// so feature-packed for that matter...)
	public int getMenuBarWidth() { return menuBar.getPreferredSize().width + 10; }

	private static JPanel aboutRow(final JLabel label)
	{
		label.setAlignmentX(Component.CENTER_ALIGNMENT);
		final JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 1));
		row.add(label);
		return row;
	}

	private static String wrapLabel(final String text, final int widthPx)
	{
		return wrapLabel(text, widthPx, false);
	}

	// Same, but with the text centered inside the reserved width. An html JLabel left-aligns
	// its text by default, so a centered caption has to say so in the style, not on the label.
	private static String wrapLabelCentered(final String text, final int widthPx)
	{
		return wrapLabel(text, widthPx, true);
	}

	private static String wrapLabel(final String text, final int widthPx, final boolean centered)
	{
		if (text.indexOf('<') >= 0 || text.indexOf('&') >= 0) { return text; }

		final int cssWidth = Math.max(30, Math.round(widthPx / 1.3f));

		return "<html><body style='width: " + cssWidth + "px;"
			+ (centered ? " text-align: center;" : "") + "'>" + text + "</body></html>";
	}
	
	public static void packDialog(final Window window, final int minWidth, final int minHeight)
	{
		window.pack();

		final Dimension size = window.getSize();
		window.setSize(Math.max(minWidth, size.width), Math.max(minHeight, size.height));
		window.validate();
	}
}
