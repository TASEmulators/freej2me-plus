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
package javax.microedition.io;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import javax.net.ssl.HttpsURLConnection;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.recompile.mobile.Mobile;

class HttpConnectionImpl implements HttpConnection, HttpsConnection, com.nttdocomo.io.HttpConnection
{
	private static final int TIMEOUT_MS = 15000;

	// Maximum size of a response body buffered for a single request. 8MB should
	// be more than enough for most J2ME/DoJa apps that call getLength() and
	// then read() the whole payload in one go.
	private static final int MAX_RESPONSE_SIZE = 8 * 1024 * 1024;

	private final String originalUrl;
	private final String resolvedUrl;
	private final boolean networkEnabled;
	private final boolean isDoJa;

	private final Map<String, String> requestProperty =
		new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);

	private String requestMethod = GET;
	private HttpURLConnection connection;
	private ByteArrayOutputStream postData;

	private byte[] responseData;
	private int responseCode = 200;
	private String responseMessage = "OK";
	private String[] headerKeys;
	private String[] headerValues;

	private boolean connected;
	private boolean closed;

	private X509Certificate sslCert;

	public HttpConnectionImpl(String url)
	{
		this.originalUrl = url;
		this.networkEnabled = Mobile.enableNetworking;
		this.isDoJa = Mobile.isDoJa;
		this.resolvedUrl = resolveUrl(url);
	}

	private static String resolveUrl(String url)
	{
		// Some patched DoJa apps hardcode "dojanetstub://" in their URLs. Strip
		// that prefix and return only the url.
		if (url != null && url.startsWith("dojanetstub://"))
		{
			return url.substring("dojanetstub://".length());
		}
		return url;
	}

	private URL parsedUrl()
	{
		try { return new URL(resolvedUrl); }
		catch (Exception e) { return null; }
	}

	private void checkOpen() throws IOException
	{
		if (closed) { throw new IOException("Connection closed: " + originalUrl); }
	}

	public void connect() throws IOException
	{
		if (!networkEnabled)
		{
			Mobile.log(Mobile.LOG_WARNING, HttpConnectionImpl.class.getName() + ": "
				+ "Http Connection requested: " + originalUrl);
			return;
		}
		checkOpen();
		if (connected) { return; }

		URL url = parsedUrl();
		if (url == null) { throw new IOException("Malformed URL: " + resolvedUrl); }

		URLConnection base = url.openConnection();
		if (!(base instanceof HttpURLConnection))
		{
			throw new IOException("Unsupported HTTP URL: " + resolvedUrl);
		}
		connection = (HttpURLConnection) base;
		connection.setConnectTimeout(TIMEOUT_MS);
		connection.setReadTimeout(TIMEOUT_MS);
		connection.setInstanceFollowRedirects(true);
		connection.setRequestMethod(requestMethod);

		// Provide a DoJa-like User-Agent if the app didn't set its own. Some
		// preserved keitai servers use it to route requests... and implementing
		// this here is pretty simple since MIDletLoader has done all the work
		// by this point.
		if (isDoJa && !requestProperty.containsKey("User-Agent"))
		{
			String platform = System.getProperty("microedition.platform");
			if (platform == null || platform.length() == 0) { platform = "FreeJ2ME-Plus"; }
			connection.setRequestProperty("User-Agent", "DOCOMO/2.0 " + platform + "(c100;TB;W24H12)");
		}
		for (Map.Entry<String, String> entry : requestProperty.entrySet())
		{
			connection.setRequestProperty(entry.getKey(), entry.getValue());
		}

		byte[] body = (postData == null) ? null : postData.toByteArray();
		if (POST.equals(requestMethod) || "PUT".equals(requestMethod))
		{
			// HttpURLConnection only sends a proper POST/PUT request once its
			// output stream has been opened.
			connection.setDoOutput(true);
			connection.setFixedLengthStreamingMode(body == null ? 0 : body.length);
			OutputStream out = connection.getOutputStream();
			try { if (body != null) { out.write(body); } }
			finally { out.close(); }
		}

		responseCode = connection.getResponseCode();
		responseMessage = connection.getResponseMessage();
		if (responseMessage == null) { responseMessage = ""; }

		if (connection instanceof HttpsURLConnection)
		{
			try
			{
				java.security.cert.Certificate[] peerCerts =
					((HttpsURLConnection) connection).getServerCertificates();
				if (peerCerts != null && peerCerts.length > 0 && peerCerts[0] instanceof X509Certificate)
				{
					sslCert = (X509Certificate) peerCerts[0];
				}
			}
			catch (Exception e) { sslCert = null; }
		}

		InputStream in = (responseCode >= 400) ? connection.getErrorStream() : connection.getInputStream();
		if (in != null)
		{
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			byte[] chunk = new byte[4096];
			int n;
			while ((n = in.read(chunk)) != -1)
			{
				if (buffer.size() + n > MAX_RESPONSE_SIZE) { throw new IOException("HTTP response too large: " + originalUrl); }
				buffer.write(chunk, 0, n);
			}
			in.close();
			responseData = buffer.toByteArray();
		}
		else { responseData = new byte[0]; }

		collectHeaders();
		connected = true;
		Mobile.log(Mobile.LOG_INFO, HttpConnectionImpl.class.getName() + ": "
			+ requestMethod + " " + resolvedUrl + " -> " + responseCode + " (" + responseData.length + " bytes)");
	}

	private void collectHeaders()
	{
		Map<String, List<String>> headers = connection.getHeaderFields();
		List<String> keys = new ArrayList<String>();
		List<String> values = new ArrayList<String>();
		if (headers != null)
		{
			if (headers.containsKey(null))
			{
				keys.add(null);
				List<String> status = headers.get(null);
				values.add(status == null || status.isEmpty() ? responseCode + " " + responseMessage : status.get(0));
			}
			for (Map.Entry<String, List<String>> entry : headers.entrySet())
			{
				if (entry.getKey() == null) { continue; }
				List<String> fieldValues = entry.getValue();
				if (fieldValues == null) { continue; }
				for (int i = 0; i < fieldValues.size(); i++)
				{
					keys.add(entry.getKey());
					values.add(fieldValues.get(i));
				}
			}
		}
		headerKeys = keys.toArray(new String[keys.size()]);
		headerValues = values.toArray(new String[values.size()]);
	}

	public String getURL() { return originalUrl; }

	public String getProtocol()
	{
		URL url = parsedUrl();
		if (url != null) { return url.getProtocol(); }
		int colon = originalUrl.indexOf(':');
		return (colon > 0) ? originalUrl.substring(0, colon) : "";
	}

	public String getHost()
	{
		URL url = parsedUrl();
		return (url == null || url.getHost() == null) ? "" : url.getHost();
	}

	public int getPort()
	{
		URL url = parsedUrl();
		return (url == null) ? 80 : (url.getPort() == -1 ? url.getDefaultPort() : url.getPort());
	}

	public String getFile()
	{
		URL url = parsedUrl();
		if (url == null) { return ""; }
		String file = url.getFile();
		return (file == null || file.length() == 0) ? "/" : file;
	}

	public String getQuery()
	{
		URL url = parsedUrl();
		String query = (url == null) ? null : url.getQuery();
		return (query == null) ? "" : query;
	}

	public String getRef()
	{
		URL url = parsedUrl();
		String ref = (url == null) ? null : url.getRef();
		return (ref == null) ? "" : ref;
	}

	public String getRequestMethod() { return requestMethod; }

	public void setRequestMethod(String method)
	{
		if (method == null) { throw new IllegalArgumentException("Null request method"); }
		requestMethod = method.toUpperCase();
	}

	public String getRequestProperty(String key)
	{
		return requestProperty.get(key);
	}

	public void setRequestProperty(String key, String value)
	{
		if (key == null) { throw new IllegalArgumentException("Null header name"); }
		if (connected || closed) { throw new IllegalStateException("Connection already established"); }
		requestProperty.put(key, value);
	}

	public SecurityInfo getSecurityInfo()
	{
		if (!networkEnabled) { return new SecurityInfoImpl(); }
		checkConnection();
		return new SecurityInfoImpl(sslCert);
	}

	public int getResponseCode() { checkConnection(); return responseCode; }

	public String getResponseMessage() { checkConnection(); return responseMessage; }

	public long getLength()
	{
		if (!networkEnabled) { return 0; }
		checkConnection();
		return (responseData == null) ? -1 : responseData.length;
	}

	public String getType() { checkConnection(); return getHeaderField("content-type"); }

	public String getEncoding() { checkConnection(); return getHeaderField("content-encoding"); }

	public long getDate()
	{
		checkConnection();
		return networkEnabled && connection != null ? connection.getDate() : 0;
	}

	public long getExpiration()
	{
		checkConnection();
		return networkEnabled && connection != null ? connection.getExpiration() : 0;
	}

	public long getLastModified()
	{
		checkConnection();
		return networkEnabled && connection != null ? connection.getLastModified() : 0;
	}

	public String getHeaderField(String name)
	{
		if (!networkEnabled) { return null; }
		checkConnection();
		return (connection == null) ? null : connection.getHeaderField(name);
	}

	public int getHeaderFieldInt(String name, int def)
	{
		String value = getHeaderField(name);
		if (value == null) { return def; }
		try { return Integer.parseInt(value.trim()); }
		catch (NumberFormatException e) { return def; }
	}

	public long getHeaderFieldDate(String name, long def)
	{
		if (!networkEnabled) { return def; }
		checkConnection();
		if (connection == null) { return def; }
		long date = connection.getHeaderFieldDate(name, def);
		return (date == 0) ? def : date;
	}

	public String getHeaderField(int n)
	{
		if (!networkEnabled) { return null; }
		checkConnection();
		return (headerValues == null || n < 0 || n >= headerValues.length) ? null : headerValues[n];
	}

	public String getHeaderFieldKey(int n)
	{
		if (!networkEnabled) { return null; }
		checkConnection();
		return (headerKeys == null || n < 0 || n >= headerKeys.length) ? null : headerKeys[n];
	}

	public InputStream openInputStream() throws UnsupportedEncodingException
	{
		if (!networkEnabled)
		{
			Mobile.log(Mobile.LOG_WARNING, HttpConnectionImpl.class.getName() + ": "
				+ "Http Connection requested: " + originalUrl);
			// DoJa apps have stubs for most network stuff, so return an empty
			// stream for it when networking is disabled.
			if (isDoJa) { return new ByteArrayInputStream(new byte[0]); }
			return null;
		}
		try
		{
			connect();
			return new ByteArrayInputStream(responseData == null ? new byte[0] : responseData);
		}
		catch (IOException e)
		{
			Mobile.log(Mobile.LOG_ERROR, HttpConnectionImpl.class.getName() + ": "
				+ "Could not open input stream for " + resolvedUrl + ": " + e.getMessage());
			UnsupportedEncodingException uee = new UnsupportedEncodingException(e.getMessage());
			uee.initCause(e);
			throw uee;
		}
	}

	public DataInputStream openDataInputStream() throws IOException
	{
		return new DataInputStream(openInputStream());
	}

	public OutputStream openOutputStream()
	{
		if (!networkEnabled)
		{
			Mobile.log(Mobile.LOG_WARNING, HttpConnectionImpl.class.getName() + ": "
				+ "'closing' http connection");
			return null;
		}
		if (connected || closed) { throw new IllegalStateException("Connection already established"); }
		if (postData == null) { postData = new ByteArrayOutputStream(); }
		return postData;
	}

	public DataOutputStream openDataOutputStream()
	{
		return new DataOutputStream(openOutputStream());
	}

	public void close()
	{
		if (!networkEnabled)
		{
			Mobile.log(Mobile.LOG_WARNING, HttpConnectionImpl.class.getName() + ": "
				+ "'closing' http connection");
			return;
		}
		if (closed) { return; }
		closed = true;
		if (connection != null)
		{
			connection.disconnect();
			connection = null;
		}
		sslCert = null;
		postData = null;
		responseData = null;
	}

	private void checkConnection()
	{
		try { connect(); }
		catch (IOException e)
		{
			Mobile.log(Mobile.LOG_ERROR, HttpConnectionImpl.class.getName() + ": "
				+ "Failed to connect to " + resolvedUrl + ": " + e.getMessage());
		}
	}
}
