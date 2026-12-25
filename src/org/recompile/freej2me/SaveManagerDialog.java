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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;

import java.io.File;
import java.io.IOException;

import java.util.Vector;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

import org.recompile.freej2me.saves.SaveManager;

public class SaveManagerDialog extends JDialog implements ActionListener
{
	private final File rmsRoot;

	private final DefaultListModel<SaveManager.App> appModel = new DefaultListModel<SaveManager.App>();
	private final JList<SaveManager.App> appList = new JList<SaveManager.App>(appModel);
	private final DefaultListModel<SaveManager.Store> storeModel = new DefaultListModel<SaveManager.Store>();
	private final JList<SaveManager.Store> storeList = new JList<SaveManager.Store>(storeModel);

	private final JComboBox<String> sortBox = new JComboBox<String>(new String[] {
		Internationalization.textFor("ui.saves.sort.lastplayed", "Last played"),
		Internationalization.textFor("ui.saves.sort.name", "Name"),
		Internationalization.textFor("ui.saves.sort.size", "Size")
	});

	private final JButton deleteAppButton = new JButton(Internationalization.textFor("ui.saves.delete", "Delete"));
	private final JButton backupButton = new JButton(Internationalization.textFor("ui.saves.backup", "Backup ZIP"));
	private final JButton importButton = new JButton(Internationalization.textFor("ui.saves.import", "Import"));
	private final JButton openFolderButton = new JButton(Internationalization.textFor("ui.saves.openfolder", "Open folder"));
	private final JButton deleteStoreButton = new JButton(Internationalization.textFor("ui.saves.deletestore", "Delete store"));
	private final JButton closeButton = new JButton(Internationalization.textFor("ui.saves.close", "Close"));

	private final JLabel statusLabel = new JLabel(" ");
	private final JLabel pathLabel = new JLabel(" ");

	private final JFileChooser chooser = new JFileChooser();

	public SaveManagerDialog(Frame owner, File rmsRoot)
	{
		super(owner, Internationalization.textFor("ui.saves.title", "Save Manager"), true);

		this.rmsRoot = rmsRoot;

		setLayout(new BorderLayout(6, 6));
		((JComponent)getContentPane()).setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

		add(buildHeader(), BorderLayout.NORTH);
		add(buildLists(), BorderLayout.CENTER);
		add(buildButtons(), BorderLayout.SOUTH);

		appList.addListSelectionListener(new ListSelectionListener()
		{
			public void valueChanged(ListSelectionEvent e)
			{
				if (!e.getValueIsAdjusting()) { updateStores(); }
			}
		});

		storeList.addListSelectionListener(new ListSelectionListener()
		{
			public void valueChanged(ListSelectionEvent e)
			{
				if (!e.getValueIsAdjusting()) { updateButtons(); }
			}
		});

		sortBox.addActionListener(this);

		getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
		getRootPane().getActionMap().put("close", new AbstractAction()
		{
			public void actionPerformed(ActionEvent e) { dispose(); }
		});

		refreshSaves();

		setSize(new Dimension(660, 560));
		setLocationRelativeTo(owner);
	}

	private Component buildHeader()
	{
		JPanel panel = new JPanel();
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

		JPanel sortRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		sortRow.add(new JLabel(Internationalization.textFor("ui.saves.sort", "Sort by:")));
		sortRow.add(sortBox);

		pathLabel.setFont(pathLabel.getFont().deriveFont(Font.PLAIN, pathLabel.getFont().getSize() - 1f));
		pathLabel.setText(rmsRoot.getAbsolutePath());

		panel.add(sortRow);
		panel.add(pathLabel);

		return panel;
	}

	private Component buildLists()
	{
		appList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		appList.setCellRenderer(new RMSInfoRenderer());

		storeList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		storeList.setCellRenderer(new RMSStoreRenderer());

		JPanel panel = new JPanel(new BorderLayout(4, 4));

		JScrollPane appScroll = new JScrollPane(appList);
		appScroll.setBorder(BorderFactory.createTitledBorder(Internationalization.textFor("ui.saves.apps", "Apps")));

		JScrollPane storeScroll = new JScrollPane(storeList);
		storeScroll.setBorder(BorderFactory.createTitledBorder(Internationalization.textFor("ui.saves.stores", "Record stores")));
		storeScroll.setPreferredSize(new Dimension(200, 110));

		panel.add(appScroll, BorderLayout.CENTER);
		panel.add(storeScroll, BorderLayout.SOUTH);

		return panel;
	}

	private Component buildButtons()
	{
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
		actions.add(deleteAppButton);
		actions.add(backupButton);
		actions.add(importButton);
		actions.add(openFolderButton);
		actions.add(deleteStoreButton);

		JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
		bottom.add(closeButton);

		JPanel panel = new JPanel(new BorderLayout(0, 4));
		panel.add(actions, BorderLayout.NORTH);
		panel.add(bottom, BorderLayout.SOUTH);

		deleteAppButton.addActionListener(this);
		backupButton.addActionListener(this);
		importButton.addActionListener(this);
		openFolderButton.addActionListener(this);
		deleteStoreButton.addActionListener(this);
		closeButton.addActionListener(this);

		return panel;
	}

	private void refreshSaves()
	{
		SaveManager.App selected = appList.getSelectedValue();
		String selectedFolder = selected != null ? selected.folder : null;

		appModel.clear();

		Vector<SaveManager.App> apps = SaveManager.scan(rmsRoot);
		SaveManager.sort(apps, getSortMode());

		int restore = -1;

		for (int i = 0; i < apps.size(); i++)
		{
			appModel.addElement(apps.elementAt(i));

			if (selectedFolder != null && selectedFolder.equals(apps.elementAt(i).folder)) { restore = i; }
		}

		if (appModel.getSize() > 0) { appList.setSelectedIndex(restore >= 0 ? restore : 0); }

		updateStores();
		updateButtons();
	}

	private int getSortMode()
	{
		int index = sortBox.getSelectedIndex();

		if (index == 1) { return SaveManager.SORT_NAME; }
		else if (index == 2) { return SaveManager.SORT_SIZE; }
		return SaveManager.SORT_LAST_PLAYED;
	}

	private void updateStores()
	{
		storeModel.clear();

		SaveManager.App app = appList.getSelectedValue();
		if (app == null) { return; }

		for (int i = 0; i < app.stores.size(); i++) { storeModel.addElement(app.stores.elementAt(i)); }
	}

	private void updateButtons()
	{
		SaveManager.App app = appList.getSelectedValue();

		deleteAppButton.setEnabled(app != null);
		backupButton.setEnabled(app != null);
		openFolderButton.setEnabled(app != null && app.dir.isDirectory());
		deleteStoreButton.setEnabled(storeList.getSelectedValue() != null);
		storeList.setEnabled(app != null);

		if (appModel.getSize() == 0) { statusLabel.setText(Internationalization.textFor("ui.saves.empty", "No saves found.")); }
	}


	public void actionPerformed(ActionEvent e)
	{
		Object source = e.getSource();

		if (source == closeButton) { dispose(); return; }
		if (source == sortBox) { refreshSaves(); return; }

		SaveManager.App app = appList.getSelectedValue();

		if (source == deleteAppButton && app != null) { deleteApp(app); }
		else if (source == deleteStoreButton) { deleteStore(); }
		else if (source == backupButton && app != null) { backup(app); }
		else if (source == importButton) { importFile(); }
		else if (source == openFolderButton) { openFolder(); }
	}

	private void deleteApp(SaveManager.App app)
	{
		if (confirm(Internationalization.textFor("ui.saves.delete.confirm",
			"Delete every record store of this app?\n This cannot be undone.")
			+ "\n\n" + app.getLabel() + "\n" + app.stores.size() + " store(s), "
			+ app.getRecordCount() + " record(s), " + SaveManager.humanBytes(app.bytes)) != JOptionPane.YES_OPTION) { return; }

		SaveManager.deleteApp(app);
		statusLabel.setText(Internationalization.textFor("ui.saves.deleted", "Deleted:") + " " + app.getLabel());

		refreshSaves();
	}

	private void deleteStore()
	{
		SaveManager.Store store = storeList.getSelectedValue();
		if (store == null) { return; }

		if (confirm(Internationalization.textFor("ui.saves.deletestore.confirm",
			"Delete this record store? The rest of the app's saves will remain. This cannot be undone.")
			+ "\n\n" + store.getLabel() + "\n" + store.ids.length + " record(s), "
			+ SaveManager.humanBytes(store.bytes)) != JOptionPane.YES_OPTION) { return; }

		SaveManager.deleteStore(store);
		statusLabel.setText(Internationalization.textFor("ui.saves.storedeleted", "Deleted store:") + " " + store.getLabel());

		refreshSaves();
	}

	private void backup(SaveManager.App app)
	{
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		chooser.setDialogTitle(Internationalization.textFor("ui.saves.backup.choose", "Where do you want to save the backup?"));

		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) { return; }

		try
		{
			File archive = SaveManager.backup(app, chooser.getSelectedFile());
			statusLabel.setText(Internationalization.textFor("ui.saves.backedup", "Save backed up to:") + " " + archive.getAbsolutePath());
		}
		catch (IOException ex) { error(Internationalization.textFor("ui.saves.backup.failed", "Backup failed:") + "\n" + ex.getMessage()); }
	}

	private void importFile()
	{
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		chooser.setDialogTitle(Internationalization.textFor("ui.saves.import.choose", "Which archive should be imported?"));

		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) { return; }

		try
		{
			Vector<String> report = SaveManager.importFile(chooser.getSelectedFile(), rmsRoot);

			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < report.size(); i++) { sb.append(report.elementAt(i)).append('\n'); }

			if (report.size() == 0)
			{
				sb.append(Internationalization.textFor("ui.saves.import.nothing", "The archive has no record stores in it."));
			}

			JTextArea area = new JTextArea(sb.toString());
			area.setEditable(false);
			area.setRows(Math.min(12, report.size() + 2));

			JOptionPane.showMessageDialog(this, new JScrollPane(area),
				Internationalization.textFor("ui.saves.import.done", "Import finished"), JOptionPane.INFORMATION_MESSAGE);

			refreshSaves();
		}
		catch (IOException ex) { error(Internationalization.textFor("ui.saves.import.failed", "Import failed:") + "\n" + ex.getMessage()); }
	}

	private void openFolder()
	{
		SaveManager.App app = appList.getSelectedValue();
		if (app == null) { return; }

		try { java.awt.Desktop.getDesktop().open(app.dir); }
		catch (Exception ex) { showPath(app.dir); } // No file manager in this system, so at the very least say where the saves are.
	}

	private void showPath(File folder)
	{
		JTextArea area = new JTextArea(folder.getAbsolutePath());
		area.setEditable(false);
		area.setLineWrap(true);

		JOptionPane.showMessageDialog(this, area,
			Internationalization.textFor("ui.saves.openfolder.path", "The saves are in this folder"),
			JOptionPane.INFORMATION_MESSAGE);
	}

	private int confirm(String message)
	{
		return JOptionPane.showConfirmDialog(this, message,
			Internationalization.textFor("ui.saves.confirm", "Are you sure?"),
			JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
	}

	private void error(String message)
	{
		JOptionPane.showMessageDialog(this, message,
			Internationalization.textFor("ui.saves.error", "Save manager"), JOptionPane.ERROR_MESSAGE);
	}

	private class RMSInfoRenderer extends JPanel implements ListCellRenderer<SaveManager.App>
	{
		private final JLabel title = new JLabel(" ");
		private final JLabel details = new JLabel(" ");
		private final JLabel folder = new JLabel(" ");

		RMSInfoRenderer()
		{
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));

			details.setFont(details.getFont().deriveFont(Font.PLAIN, details.getFont().getSize() - 1f));
			folder.setFont(folder.getFont().deriveFont(Font.PLAIN, folder.getFont().getSize() - 2f));

			add(title);
			add(details);
			add(folder);
		}

		public Component getListCellRendererComponent(JList<? extends SaveManager.App> list, SaveManager.App app,
			int index, boolean isSelected, boolean cellHasFocus)
		{
			String subtitle = app.getSubtitle();

			title.setText(app.getLabel() + (app.problem == null ? "" : "  (!)"));
			details.setText(app.stores.size() + " store(s), " + app.getRecordCount() + " record(s) - "
				+ SaveManager.humanBytes(app.bytes) + " - " + SaveManager.formatDate(app.lastModified)
				+ (subtitle.length() > 0 ? " - " + subtitle : ""));
			folder.setText(app.folder);

			title.setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
			details.setForeground(isSelected ? list.getSelectionForeground() : new Color(96, 96, 96));
			folder.setForeground(isSelected ? list.getSelectionForeground() : new Color(140, 140, 140));

			setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());

			return this;
		}
	}

	private class RMSStoreRenderer extends JLabel implements ListCellRenderer<SaveManager.Store>
	{
		public Component getListCellRendererComponent(JList<? extends SaveManager.Store> list, SaveManager.Store store,
			int index, boolean isSelected, boolean cellHasFocus)
		{
			setText(store.getLabel() + "  -  " + store.ids.length + " rec, "
				+ SaveManager.humanBytes(store.bytes) + ", " + SaveManager.formatDate(store.written)
				+ (store.problem != null ? "  (!) " + store.problem : ""));

			setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
			setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
			setOpaque(true);
			setBorder(BorderFactory.createEmptyBorder(1, 4, 1, 4));

			return this;
		}
	}
}
