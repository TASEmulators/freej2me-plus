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
	along with FreeJ2ME.  If not, see http://www.gnu.org/licenses/.
*/
package javax.microedition.io;

import javax.microedition.pki.Certificate;
import javax.microedition.pki.X509CertificateImpl;

import javax.net.ssl.SSLSession;
import java.security.cert.X509Certificate;

public class SecurityInfoImpl implements SecurityInfo
{
	private final SSLSession session;
	private final X509Certificate cert;

	public SecurityInfoImpl(SSLSession session)
	{
		this.session = session;
		this.cert = null;
	}

	public SecurityInfoImpl(X509Certificate cert)
	{
		this.session = null;
		this.cert = cert;
	}

	public SecurityInfoImpl()
	{
		this.session = null;
		this.cert = null;
	}

	private Certificate serverCert()
	{
		if (cert != null) { return new X509CertificateImpl(cert); }
		if (session != null)
		{
			try
			{
				Object[] peerCerts = session.getPeerCertificates();
				if (peerCerts != null && peerCerts.length > 0 && peerCerts[0] instanceof X509Certificate)
				{
					return new X509CertificateImpl((X509Certificate) peerCerts[0]);
				}
			}
			catch (Exception e) { }
		}
		return null;
	}

	public String getCipherSuite() { return (session == null) ? null : session.getCipherSuite(); }

	public String getProtocolName() { return (session == null) ? null : session.getProtocol(); }

	// SSLSession.getProtocol also returns the version 
	public String getProtocolVersion() { return (session == null) ? null : session.getProtocol(); }

	public Certificate getServerCertificate() { return serverCert(); }
}
