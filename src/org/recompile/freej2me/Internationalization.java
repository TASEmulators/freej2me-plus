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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

// Internationalization support for FreeJ2ME-Plus' FJGUI. Libretro most likely
// needs its own thing so this only covers standalone.
// 
// English is used by default, and also as a fallback, so partial translations
// remain valid.
// Whenever a new menu option or text/label of any kind is being added to the
// GUI, it must be set as folows:
// label.setText(Internationalization.textFor("ui.menu.file.open", "Open JAR / JAD / KJX / MSD File"));
public final class Internationalization
{
	public static final String DEFAULT_LANGUAGE = "en";

	private static final String TRANSLATIONS = "/org/recompile/freej2me/i18n/";

	private static Map<String, String> table = new HashMap<String, String>();
	private static Map<String, String> names = new HashMap<String, String>();
	private static String language = DEFAULT_LANGUAGE;

	public static synchronized void init(final String setting)
	{
		if (setting == null || setting.length() == 0 || "auto".equalsIgnoreCase(setting))
		{
			language = normalize(Locale.getDefault().toString());
		}
		else { language = normalize(setting); }
		
		// Load the index of supported translations first.
		names = new HashMap<String, String>();
		try
		{
			InputStream in = Internationalization.class.getResourceAsStream(TRANSLATIONS + "index.properties");
			if (in == null)
			{
				final File f = new File(new File("strings"), "index.properties");
				if (f.isFile()) { in = new FileInputStream(f); }
			}
			if (in != null) { parseFields(in, names); }
		}
		catch (Exception e) { System.err.println("[i18n] " + e); }

		// Now for the currently configured language...
		table = new HashMap<String, String>();
		if (!DEFAULT_LANGUAGE.equals(language))
		{
			boolean loaded = loadTranslation(language);

			// We really only care for the first part of the lang code for now
			// (zh-CN gets truncated to zh, ru-RU becomes ru, etc). If needed
			// this can be removed for proper matching of strings.
			if (!loaded && language.length() > 2) { loaded = loadTranslation(language.substring(0, 2)); }

			if (!loaded)
			{
				// Locales like en-US or en-GB resolve to English, which is built in anyway.
				if (!language.toLowerCase().startsWith(DEFAULT_LANGUAGE))
				{
					System.err.println("[i18n] no translation for '" + language + "', using English");
				}
				language = DEFAULT_LANGUAGE;
			}
		}
	}

	public static String textFor(final String key, final String english)
	{
		final String s = table.get(key);
		return (s == null) ? english : s;
	}

	public static String[] getAvailableLanguages()
	{
		final String[] out = new String[names.size()];
		names.keySet().toArray(out);
		java.util.Arrays.sort(out);
		return out;
	}

	public static String getLanguageName(final String code)
	{
		final String n = names.get(code);
		return (n == null) ? code : n;
	}

	private static String normalize(final String tag)
	{
		String s = tag.trim().replace('_', '-');
		final int dash = s.indexOf('-');
		if (dash < 0) { return s.toLowerCase(); }
		return s.substring(0, dash).toLowerCase() + s.substring(dash).toUpperCase();
	}

	private static boolean loadTranslation(final String lang)
	{
		final String name = "freej2me_plus_" + lang + ".properties";

		try
		{
			final InputStream in = Internationalization.class.getResourceAsStream(TRANSLATIONS + name);
			if (in != null && parseFields(in, table) > 0) { return true; }
		}
		catch (Exception e) { System.err.println("[i18n] " + e); }

		return false;
	}

	// Parses translations into the key-value map, so we can use them in textFor
	private static int parseFields(final InputStream raw, final Map<String, String> translationMap)
	{
		int mergedFields = 0;
		BufferedReader r = null;

		try
		{
			r = new BufferedReader(new InputStreamReader(raw, "UTF-8"));
			String line;

			while ((line = r.readLine()) != null)
			{
				line = line.trim();
				if (line.length() == 0 || line.charAt(0) == '#' || line.charAt(0) == '!') { continue; }

				final int eq = line.indexOf('=');
				if (eq <= 0) { continue; }

				final String key = line.substring(0, eq).trim();
				String value = line.substring(eq + 1).trim();

				// \n and \t are the only escapes needed on translations
				value = value.replace("\\n", "\n").replace("\\t", "\t");

				if (translationMap.put(key, value) == null) { mergedFields++; }
			}
		}
		catch (Exception e) { System.err.println("[i18n] " + e); }
		finally
		{ 
			try
			{ 
				if (r != null) { r.close(); }
			}
			catch (Exception e) { }
		}

		return mergedFields;
	}
}
