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
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.FilenameFilter;
import java.io.IOException;

import javax.bluetooth.LocalDevice;
import javax.bluetooth.impls.NetworkTransport;
import javax.bluetooth.impls.WanLink;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

import org.recompile.mobile.Mobile;
import org.recompile.mobile.MobilePlatform;

public class NetplayDialog extends JDialog
{
	private static final int AUTO_REFRESH_MS = 2000;
	private static final int MAX_DEVICE_NAME_LENGTH = 24;

	private final DefaultListModel<NetworkTransport.PeerAnnouncement> peerListModel;
	private final JList<NetworkTransport.PeerAnnouncement> peerList;
	private final JLabel localInfoLabel;
	private final JLabel internetLabel;
	private final JLabel localBroadcastLabel;
	private final JLabel statusLabel;
	private String relayProblem;
	private final JButton refreshButton;
	private final JButton connectButton;
	private final JButton setDevNameButton;
	private final JButton setRelayButton;
	private final JButton closeButton;
	private final JTextArea deviceName;
	private final JTextArea relayAddr;
	private final Timer autoRefreshTimer;

	private Config config;
	private NetworkTransport.PeerAnnouncement selectedPeer;

	public NetplayDialog(Frame owner, String name, Config config)
	{
		super(owner, name, false);
		this.config = config;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		peerListModel = new DefaultListModel<NetworkTransport.PeerAnnouncement>();
		peerList = new JList<NetworkTransport.PeerAnnouncement>(peerListModel);
		peerList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

		localInfoLabel = new JLabel(" ");
		internetLabel = new JLabel(" ");
		localBroadcastLabel = new JLabel(" ");
		statusLabel = new JLabel(" ");

		refreshButton = new JButton(Internationalization.textFor("ui.btn.refresh", "Refresh"));
		connectButton = new JButton(Internationalization.textFor("ui.btn.connect", "Connect"));
		setDevNameButton = new JButton(Internationalization.textFor("ui.btn.setname", "Set Name"));
		setRelayButton = new JButton(Internationalization.textFor("ui.btn.setrelay", "Set Relay"));
		connectButton.setEnabled(false);
		closeButton = new JButton(Internationalization.textFor("ui.btn.close", "Close"));

		FJGUI.flattenButton(refreshButton);
		FJGUI.flattenButton(connectButton);
		FJGUI.flattenButton(setDevNameButton);
		FJGUI.flattenButton(setRelayButton);
		FJGUI.flattenButton(closeButton);

		deviceName = new JTextArea(config.sysSettings.get("netplayDeviceName"));
		deviceName.setRows(1);
		deviceName.setForeground(Color.BLACK);
		deviceName.setBackground(new Color(238, 238, 238));
		deviceName.setFont(new Font("Dialog", Font.BOLD | Font.ITALIC, 12));
		deviceName.setBorder(BorderFactory.createEtchedBorder());

		relayAddr = new JTextArea(config.sysSettings.get("netplayRendezvous"));
		relayAddr.setRows(1);
		relayAddr.setForeground(Color.BLACK);
		relayAddr.setBackground(new Color(238, 238, 238));
		relayAddr.setFont(new Font("Dialog", Font.BOLD | Font.ITALIC, 12));
		relayAddr.setBorder(BorderFactory.createEtchedBorder());

		refreshButton.addActionListener(new ActionListener()
		{
			public void actionPerformed(ActionEvent e) { refreshPeers(); }
		});
		connectButton.addActionListener(new ActionListener()
		{
			public void actionPerformed(ActionEvent e) { connectToPeer(); }
		});
		setDevNameButton.addActionListener(new ActionListener()
		{
			public void actionPerformed(ActionEvent e) { setNewDeviceName(); }
		});
		setRelayButton.addActionListener(new ActionListener()
		{
			public void actionPerformed(ActionEvent e) { setNewRelayAddr(); }
		});
		closeButton.addActionListener(new ActionListener()
		{
			public void actionPerformed(ActionEvent e) { dispose(); }
		});

		peerList.addListSelectionListener(new ListSelectionListener()
		{
			public void valueChanged(ListSelectionEvent e)
			{
				if (e.getValueIsAdjusting()) { return; }
				selectedPeer = peerList.getSelectedValue();
				connectButton.setEnabled(selectedPeer != null);
			}
		});

		// Layout
		JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
		mainPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JPanel devNamePanel = new JPanel(new BorderLayout(6, 6));
		devNamePanel.add(new JLabel(Internationalization.textFor("ui.netplay.thisdevice", "This device:")), BorderLayout.WEST);
		devNamePanel.add(deviceName, BorderLayout.CENTER);
		devNamePanel.add(setDevNameButton, BorderLayout.EAST);

		JPanel relayNamePanel = new JPanel(new BorderLayout(6, 6));
		relayNamePanel.add(new JLabel(Internationalization.textFor("ui.netplay.relayaddr", "Relay Address:")), BorderLayout.WEST);
		relayNamePanel.add(relayAddr, BorderLayout.CENTER);
		relayNamePanel.add(setRelayButton, BorderLayout.EAST);

		JPanel headerPanel = new JPanel(new BorderLayout(0, 4));
		headerPanel.add(localInfoLabel, BorderLayout.SOUTH);
		headerPanel.add(localBroadcastLabel, BorderLayout.CENTER);
		headerPanel.add(internetLabel, BorderLayout.NORTH);
		devNamePanel.add(relayNamePanel, BorderLayout.SOUTH);
		relayNamePanel.add(headerPanel, BorderLayout.SOUTH);
		mainPanel.add(devNamePanel, BorderLayout.NORTH);

		JScrollPane scrollPane = new JScrollPane(peerList);
		scrollPane.setPreferredSize(new Dimension(440, 180));
		mainPanel.add(scrollPane, BorderLayout.CENTER);

		JPanel buttonPanel = new JPanel(new BorderLayout(10, 0));
		buttonPanel.add(statusLabel, BorderLayout.CENTER);
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
		buttons.add(refreshButton);
		buttons.add(connectButton);
		buttons.add(closeButton);
		buttonPanel.add(buttons, BorderLayout.EAST);
		mainPanel.add(buttonPanel, BorderLayout.SOUTH);

		setContentPane(mainPanel);
		setResizable(false);

		// Keep the list fresh while the dialog is open: announcements from
		// peers arrive every few seconds and land in the list.
		autoRefreshTimer = new Timer(AUTO_REFRESH_MS, new ActionListener()
		{
			public void actionPerformed(ActionEvent e)
			{
				if (isVisible()) { repopulatePeerList(); }
			}
		});

		addWindowListener(new WindowAdapter()
		{
			public void windowClosed(WindowEvent e) { autoRefreshTimer.stop(); }
		});

		// Make sure the LAN transport is running, then scan for players
		if (NetworkTransport.getInstance() != null) { return; }
		try { LocalDevice.getLocalDevice(); }
		catch (Exception e)
		{
			Mobile.log(Mobile.LOG_ERROR, NetplayDialog.class.getName() + ": " + "[Netplay] Failed to start Bluetooth transport: " + e.getMessage());
		}
		updatelocalInfoLabel();
		repopulatePeerList();
		refreshPeers();
		autoRefreshTimer.start();
		FJGUI.packDialog(this, 480, 340);
	}

	private void setNewRelayAddr()
	{
		// Check if the relay address is valid, WanLink handles the connection,
		// so that's where we also do the validation.
		String spec = relayAddr.getText().trim();
		String problem = WanLink.checkSpec(spec);

		// There is a problem with the address, keep it as is and mark it red
		// so that the user has a better indicator that it's invalid.
		if (problem != null)
		{
			relayAddr.setForeground(Color.RED);
			relayProblem = Internationalization.textFor("ui.netplay.badaddr", "not a valid relay address (host[:port[:port]])");
			updatelocalInfoLabel();
			return;
		}

		relayAddr.setForeground(Color.BLACK);
		relayProblem = null;
		relayAddr.setText(spec);
		config.updateSysSetting("netplayRendezvous", spec);
		NetworkTransport.restartWan();
		updatelocalInfoLabel();
		refreshPeers();
	}

	private void setNewDeviceName()
	{
		// Sanitize device name: ASCII only, no special chars aside from "-" and
		// "_", spaces become underlines, max 24 characters, multiple
		// underlines get collapsed.
		String devName = deviceName.getText().trim().replaceAll("\\s+", "_");
		devName = devName.replaceAll("[^A-Za-z0-9_-]", "");
		devName = devName.replaceAll("_+", "_");
		if (devName.length() > MAX_DEVICE_NAME_LENGTH)
		{
			devName = devName.substring(0, MAX_DEVICE_NAME_LENGTH);
		}
		deviceName.setText(devName);
		
		config.updateSysSetting("netplayDeviceName", devName);

		// Sync this instance's name on the rendezvous server so that people
		// looking at the internet list can see the name the user just typed.
		WanLink wan = WanLink.getInstance();
		if (wan != null) { wan.rename(devName); }
	}

	private void updatelocalInfoLabel()
	{
		NetworkTransport transport = NetworkTransport.getInstance();
		if (transport == null)
		{
			localInfoLabel.setText(Internationalization.textFor("ui.netplay.nolan", "Bluetooth LAN transport is not available."));
			localBroadcastLabel.setText(Internationalization.textFor("ui.netplay.nobroadcast", "Broadcasting disabled"));
			internetLabel.setText(Internationalization.textFor("ui.netplay.nointernet", "Internet play: off"));
			relayAddr.setForeground((relayProblem == null) ? Color.BLACK : Color.RED);
			appendNote(relayProblem);
			return;
		}

		String jar = transport.getLocalJarFilename();
		String broadcasting = (jar != null && jar.length() > 0) ? jar : "no game loaded yet";
		localInfoLabel.setText(Internationalization.textFor("ui.netplay.thisdevice", "This device:") + " " + transport.getLocalBtAddr() + " @ "
			+ transport.getLocalIp() + ":" + transport.getAnnouncePort());
		localBroadcastLabel.setText(Internationalization.textFor("ui.netplay.broadcast", "Broadcasting:") + " " + broadcasting);

		WanLink wan = WanLink.getInstance();
		String note = relayProblem;
		boolean unknownHost = false;
		if (wan == null)
		{
			String off = Internationalization.textFor("ui.netplay.nointernet", "Internet play: off");
			internetLabel.setText(Mobile.enableNetworking
				? off + " (" + Internationalization.textFor("ui.netplay.norelay", "set the relay address above to enable") + ")"
				: off + " (" + Internationalization.textFor("ui.netplay.netdisabled", "networking disabled in FreeJ2ME-Plus") + ")");
		}
		else
		{
			// If the host wasn't resolved, notify as such, otherwise the user
			// will see a constant "retrying" indicator that amounts to nothing.
			unknownHost = !wan.isConnected() && wan.isUnresolvable();
			if (unknownHost && note == null)
			{
				note = Internationalization.textFor("ui.netplay.badhost", "unknown host - the relay name does not resolve");
				relayAddr.setForeground(Color.RED);
			}
			
			String key = wan.getIdentity().getPubkey();
			internetLabel.setText(Internationalization.textFor("ui.netplay.internet", "Internet play:")
				+ " " + key.substring(0, 8) + " @ " + wan.getServerHost() + ":" + wan.getControlPort()
				+ (wan.isConnected() || unknownHost ? "" : Internationalization.textFor("ui.netplay.reconnecting", " (offline, retrying)")));
		}

		relayAddr.setForeground((relayProblem != null || unknownHost) ? Color.RED : Color.BLACK);
		appendNote(note);
	}

	// Appends the relay problem (if any) to the netplay indicator (better than
	// duplicating code around)
	private void appendNote(String note)
 	{
		if (note == null) { return; }
 		internetLabel.setText("<html>" + internetLabel.getText().replace("&", "&amp;").replace("<", "&lt;")
			+ "<br>" + note + "</html>");
 	}

	void refreshPeers()
	{
		final NetworkTransport transport = NetworkTransport.getInstance();
		if (transport == null)
		{
			statusLabel.setText(Internationalization.textFor("ui.netplay.nostart", "Bluetooth unavailable - transport failed to start."));
			return;
		}

		// Check the network to see who's there instead of waiting them to
		// announce themselves again, otherwise finding peers on the dialog
		// would be very slow.
		new Thread(new Runnable()
		{
			public void run() { transport.sendProbe(); }
		}, "Netplay-Probe").start();

		// Do the same over the internet.
		final WanLink wan = WanLink.getInstance();
		
		if (wan != null)
		{
			new Thread(new Runnable()
			{
				public void run() { wan.refreshPeers(); }
			}, "Netplay-Wan-List").start();
		}

		repopulatePeerList();
	}

	private void repopulatePeerList()
	{
		NetworkTransport transport = NetworkTransport.getInstance();
		if (transport == null) { return; }

		NetworkTransport.PeerAnnouncement[] peers = transport.getDiscoveredPeers();

		// Remember the selection by address so refreshes don't drop it
		String selectedAddr = (selectedPeer != null) ? selectedPeer.btAddr : null;

		peerListModel.clear();
		NetworkTransport.PeerAnnouncement toSelect = null;
		for (int i = 0; i < peers.length; i++)
		{
			peerListModel.addElement(peers[i]);
			if (peers[i].btAddr.equals(selectedAddr)) { toSelect = peers[i]; }
		}

		if (toSelect != null) { peerList.setSelectedValue(toSelect, false); }
		else if (selectedAddr != null)
		{
			selectedPeer = null;
			connectButton.setEnabled(false);
		}

		if (peers.length == 0) { statusLabel.setText(Internationalization.textFor("ui.netplay.noplayers", "No players found yet...")); }
		else { statusLabel.setText(Internationalization.textFor("ui.netplay.players", "Players found:") + " " + peers.length); }

		updatelocalInfoLabel();
	}

	private void connectToPeer()
	{
		// Capture the selection so a list update doesn't drop the currently
		// selected peer's info.
		final NetworkTransport.PeerAnnouncement peer = selectedPeer;
		if (peer == null) { return; }

		boolean hasJarInfo = peer.jarFilename != null && peer.jarFilename.length() > 0;
		String jarHint = hasJarInfo ? peer.jarFilename + " [" + peer.jarMD5 + "]" : "";
		String chooserTitle;
		if (hasJarInfo)
		{
			chooserTitle = "Select JAR (host is running: " + jarHint + ")";
			if (chooserTitle.length() > 80) { chooserTitle = chooserTitle.substring(0, 77) + "..."; }
		}
		else { chooserTitle = "Host has no jar running, coordinate with them if possible."; }

		File jarFile = pickJarFile(chooserTitle);
		if (jarFile == null) { return; } // Load was cancelled

		if (!jarFile.isFile() || !(jarFile.getName().toLowerCase().endsWith(".jar") ||
			jarFile.getName().toLowerCase().endsWith(".kjx")))
		{
			JOptionPane.showMessageDialog(this,
				"Please select a valid JAR/KJX file.",
				"Invalid File", JOptionPane.ERROR_MESSAGE);
			return;
		}

		String endpoint = peer.isRemote()
			? peer.btAddr : peer.ip + ":" + peer.port;
		String message = "Join " + peer.friendlyName;
		if (hasJarInfo && !jarFile.getName().equalsIgnoreCase(peer.jarFilename))
		{
			message += " -> ( " + jarHint +  " )";
		}
		message	+= "?\n\nYour JAR/KJX: " + jarFile.getName() + "\n";
		message	+= "Player endpoint: " + endpoint + "\n";
		if (peer.isRemote())
		{
			message += "Connection: over the internet (relay)\n";
		}
		message += "\n";
		message	+= "FreeJ2ME-Plus will restart to load the game and connect.";
		

		int answer = JOptionPane.showConfirmDialog(this, message,
			"Confirm Netplay", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (answer != JOptionPane.OK_OPTION) { return; }

		// Call for a restart in order to connect to the host.
		Mobile.netPlayCMD = "--netplay=" + endpoint;
		MobilePlatform.fileName = jarFile.toURI().toString();
		Mobile.restartApp();
	}

	private File pickJarFile(String title)
	{
		FileDialog filePicker = new FileDialog(this, title, FileDialog.LOAD);
		filePicker.setFilenameFilter(new FilenameFilter()
		{
			public boolean accept(File dir, String name)
			{
				return name.toLowerCase().endsWith(".jar") || name.toLowerCase().endsWith(".kjx");
			}
		});
		filePicker.setVisible(true);

		String filename = filePicker.getFile();
		if (filename == null) { return null; }
		return new File(filePicker.getDirectory(), filename);
	}
}
