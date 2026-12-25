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
package org.recompile.freej2me.saves;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;

import java.text.Collator;
import java.text.SimpleDateFormat;

import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Vector;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import javax.microedition.rms.RecordStore;

public final class SaveManager
{
	public static final int SORT_LAST_PLAYED = 0;
	public static final int SORT_NAME = 1;
	public static final int SORT_SIZE = 2;

	public static final class Store
	{
		public File headerFile;
		public String baseName;

		public String name;
		public String vendor;
		public String suite;
		public String version;
		public String charset;

		public int[] ids = new int[0];
		public long written;
		public long bytes;
		public String problem;

		public final Vector<File> recordFiles = new Vector<File>();

		public String getLabel() { return name != null && name.length() > 0 ? name : "(unreadable header) " + baseName; }
	}

	public static final class App
	{
		public File dir;
		public String folder;

		public String name;
		public String vendor;
		public String version;
		public String problem;

		public long lastModified;
		public long bytes;

		public final Vector<Store> stores = new Vector<Store>();

		public String getLabel() { return name != null && name.length() > 0 ? name : folder; }

		public String getSubtitle()
		{
			if (vendor == null) { return version != null ? "v" + version : ""; }
			return version != null ? vendor + " v" + version : vendor;
		}

		public int getRecordCount()
		{
			int count = 0;
			for (int i = 0; i < stores.size(); i++) { count += stores.elementAt(i).ids.length; }
			return count;
		}
	}

	public static Vector<App> scan(File rmsRoot)
	{
		Vector<App> apps = new Vector<App>();
		File[] dirs = rmsRoot == null ? null : rmsRoot.listFiles();
		if (dirs == null) { return apps; }

		for (int i = 0; i < dirs.length; i++)
		{
			if (dirs[i].isDirectory() && !dirs[i].getName().startsWith(".")) { apps.addElement(readApp(dirs[i])); }
		}

		sort(apps, SORT_LAST_PLAYED);
		return apps;
	}

	private static App readApp(File dir)
	{
		App app = new App();
		app.dir = dir;
		app.folder = dir.getName();
		app.name = RecordStore.parseBaseDirName(app.folder);

		File[] files = dir.listFiles();
		long newestFile = 0;

		for (int i = 0; files != null && i < files.length; i++)
		{
			app.bytes += files[i].length();
			newestFile = Math.max(newestFile, files[i].lastModified());

			if (!files[i].getName().endsWith(".rms")) { continue; }

			Store store = readStore(files[i], app.name);
			app.stores.addElement(store);

			if (app.name == null && store.suite != null && store.suite.length() > 0) { app.name = store.suite; }
			if (app.vendor == null) { app.vendor = store.vendor; }
			if (app.version == null) { app.version = store.version; }
			if (store.written > 0) { app.lastModified = Math.max(app.lastModified, store.written); }
			if (store.problem != null && app.problem == null) { app.problem = store.getLabel() + ": " + store.problem; }
		}

		if (app.lastModified == 0) { app.lastModified = newestFile; }

		return app;
	}

	private static Store readStore(File headerFile, String suiteHint)
	{
		Store store = new Store();
		store.headerFile = headerFile;
		store.baseName = headerFile.getName().substring(0, headerFile.getName().length() - 4);

		File[] files = headerFile.getParentFile().listFiles();

		for (int i = 0; files != null && i < files.length; i++)
		{
			String fileName = files[i].getName();

			if (!fileName.startsWith(store.baseName + ".")) { continue; }
			if (number(fileName.substring(store.baseName.length() + 1)) < 1) { continue; } // This has to be an id.

			store.recordFiles.addElement(files[i]);
			store.bytes += files[i].length();
		}

		try { store.bytes += parse(store, read(new FileInputStream(headerFile)), suiteHint); }
		catch (IOException e) { store.problem = "unreadable header"; }

		return store;
	}

	private static long parse(Store store, byte[] data, String suiteHint)
	{
		Map<String, String> values = headerFields(data, suiteHint, store);

		if (values == null) { store.problem = "unreadable header"; return data.length; }

		store.name = values.get("recordName");
		store.suite = values.get("ownerName");
		store.vendor = values.get("ownerVendor");
		store.version = values.get("ownerVersion");
		store.written = number(values.get("lastModified"));

		if (store.name == null && store.suite == null) { store.problem = "header has no store name"; }

		String ids = values.get("ids");
		if (ids == null) { return data.length; }

		String[] parts = ids.replace("[", "").replace("]", "").split(",");
		Vector<Integer> list = new Vector<Integer>();

		for (int i = 0; i < parts.length; i++)
		{
			int id = (int)number(parts[i].trim());
			if (id > 0) { list.addElement(Integer.valueOf(id)); }
		}

		store.ids = new int[list.size()];
		for (int i = 0; i < store.ids.length; i++) { store.ids[i] = list.elementAt(i).intValue(); }

		return data.length;
	}

	private static Map<String, String> headerFields(byte[] data, String suiteHint, Store store)
	{
		String[] candidates = { "UTF-8", System.getProperty("file.encoding", "UTF-8"), "Shift_JIS", "EUC_KR" };
		Map<String, String> fallback = null;

		for (int i = 0; i < candidates.length; i++)
		{
			String text = decode(data, candidates[i]);
			if (text == null || text.indexOf('{') == -1) { continue; }

			Map<String, String> values = fields(text);

			if (suiteHint == null || suiteHint.equals(values.get("ownerName")))
			{
				store.charset = candidates[i];
				return values;
			}

			if (fallback == null)
			{
				fallback = values;
				store.charset = candidates[i];
			}
		}

		return fallback;
	}

	private static String decode(byte[] data, String charsetName)
	{
		try
		{
			CharsetDecoder decoder = Charset.forName(charsetName).newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT);

			return decoder.decode(ByteBuffer.wrap(data)).toString();
		}
		catch (Exception e) { return null; }
	}

	private static Map<String, String> fields(String text)
	{
		Map<String, String> values = new HashMap<String, String>();
		String[] lines = text.split("\n");

		for (int i = 0; i < lines.length; i++)
		{
			String line = lines[i].trim();

			if (line.length() < 4 || line.charAt(0) != '"') { continue; }

			int keyEnd = line.indexOf('"', 1);
			int colon = keyEnd == -1 ? -1 : line.indexOf(':', keyEnd);
			if (colon == -1) { continue; }

			String value = line.substring(colon + 1).trim().replaceAll(",$", "");
			if (value.startsWith("\"")) { value = value.substring(1); }
			if (value.endsWith("\"")) { value = value.substring(0, value.length() - 1); }

			values.put(line.substring(1, keyEnd), value);
		}

		return values;
	}

	public static void sort(Vector<App> apps, final int mode)
	{
		Collections.sort(apps, new Comparator<App>()
		{
			private final Collator collator = newCollator();

			public int compare(App left, App right)
			{
				if (mode == SORT_NAME)
				{
					int result = collator.compare(left.getLabel(), right.getLabel());
					if (result != 0) { return result; }
				}
				else if (mode == SORT_SIZE)
				{
					if (left.bytes != right.bytes) { return left.bytes > right.bytes ? -1 : 1; }
				}
				else if (left.lastModified != right.lastModified) { return left.lastModified > right.lastModified ? -1 : 1; }

				return left.folder.compareTo(right.folder);
			}
		});
	}

	private static Collator newCollator()
	{
		Collator collator = Collator.getInstance(Locale.getDefault());
		collator.setStrength(Collator.PRIMARY);
		return collator;
	}

	public static String humanBytes(long bytes)
	{
		if (bytes < 1024) { return bytes + " B"; }
		if (bytes < 1024 * 1024) { return String.format(Locale.US, "%.1f KB", bytes / 1024.0); }
		return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
	}

	public static String formatDate(long time)
	{
		if (time <= 0) { return "-"; }

		return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(time));
	}

	// RMS Management functions. Usual stuff like backups, deletion, import...
	
	public static File backup(App app, File destination) throws IOException
	{
		destination.mkdirs();

		File archive = new File(destination, cleanName(app.getLabel()) + "-"
			+ new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date()) + ".zip");

		ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive));

		try
		{
			for (int i = 0; i < app.stores.size(); i++)
			{
				Store store = app.stores.elementAt(i);

				addToZip(zip, store.headerFile);

				for (int j = 0; j < store.recordFiles.size(); j++) { addToZip(zip, store.recordFiles.elementAt(j)); }
			}
		}
		finally { zip.close(); }

		return archive;
	}

	public static void deleteStore(Store store)
	{
		store.headerFile.delete();

		for (int i = 0; i < store.recordFiles.size(); i++) { store.recordFiles.elementAt(i).delete(); }
	}

	public static void deleteApp(App app)
	{
		File[] files = app.dir.listFiles();

		for (int i = 0; files != null && i < files.length; i++) { files[i].delete(); }

		app.dir.delete();
	}

	public static Vector<String> importFile(File archive, File rmsRoot) throws IOException
	{
		Vector<String> report = new Vector<String>();
		ZipFile zip = new ZipFile(archive);

		try
		{
			Enumeration<? extends ZipEntry> entries = zip.entries();

			while (entries.hasMoreElements())
			{
				ZipEntry entry = entries.nextElement();
				if (!entry.getName().endsWith(".rms")) { continue; }

				report.addElement(restoreStore(zip, entry, rmsRoot));
			}
		}
		finally { zip.close(); }

		return report;
	}

	private static String restoreStore(ZipFile zip, ZipEntry headerEntry, File rmsRoot) throws IOException
	{
		byte[] data = read(zip.getInputStream(headerEntry));
		Store store = new Store();
		parse(store, data, null);

		int slash = headerEntry.getName().lastIndexOf('/');
		String folder = slash == -1 ? "" : headerEntry.getName().substring(0, slash + 1);
		String sourceBase = headerEntry.getName().substring(slash + 1, headerEntry.getName().length() - 4);

		String suite = store.suite != null && store.suite.length() > 0 ? store.suite : RecordStore.parseBaseDirName(folder);
		if (suite == null) { return headerEntry.getName() + ": no app name in it, skipped"; }

		File dir = new File(rmsRoot, RecordStore.generateDirName(suite));
		dir.mkdirs();

		String base = store.name != null && store.name.length() > 0
			? RecordStore.generateBaseName(store.vendor, suite, store.name) : sourceBase;

		File existing = new File(dir, base + ".rms");
		if (existing.isFile()) { deleteStore(readStore(existing, suite)); }

		write(new File(dir, base + ".rms"), data);

		int records = 0;

		for (int i = 0; i < store.ids.length; i++)
		{
			ZipEntry record = zip.getEntry(folder + sourceBase + "." + store.ids[i]);
			if (record == null) { continue; }

			write(new File(dir, base + "." + store.ids[i]), read(zip.getInputStream(record)));
			records++;
		}

		return suite + " / " + (store.name != null && store.name.length() > 0 ? store.name : base)
			+ ": " + records + " record(s) restored";
	}

	private static long number(String value)
	{
		try { return Long.parseLong(value.trim()); }
		catch (Exception e) { return 0; }
	}

	private static String cleanName(String name)
	{
		String safe = RecordStore.cleanDirName(name == null ? "" : name).trim();

		return safe.length() == 0 ? "saves" : (safe.length() > 64 ? safe.substring(0, 64) : safe);
	}

	private static void addToZip(ZipOutputStream zip, File file) throws IOException
	{
		zip.putNextEntry(new ZipEntry(file.getName()));
		zip.write(read(new FileInputStream(file)));
		zip.closeEntry();
	}

	private static void write(File file, byte[] data) throws IOException
	{
		FileOutputStream out = new FileOutputStream(file);

		try { out.write(data); }
		finally { out.close(); }
	}

	private static byte[] read(InputStream in) throws IOException
	{
		try
		{
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[8192];
			int read;

			while ((read = in.read(buffer)) > 0) { out.write(buffer, 0, read); }

			return out.toByteArray();
		}
		finally { in.close(); }
	}
}
