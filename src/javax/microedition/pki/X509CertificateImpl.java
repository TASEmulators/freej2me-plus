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
package javax.microedition.pki;

import java.security.cert.X509Certificate;

public class X509CertificateImpl implements Certificate
{
	private final X509Certificate cert;

	public X509CertificateImpl(X509Certificate cert) { this.cert = cert; }

	public String getSubject() { return (cert == null) ? null : cert.getSubjectX500Principal().getName(); }

	public String getIssuer() { return (cert == null) ? null : cert.getIssuerX500Principal().getName(); }

	public String getType() { return "X.509"; }

	public String getVersion() { return (cert == null) ? null : Integer.toString(cert.getVersion()); }

	public String getSigAlgName() { return (cert == null) ? null : cert.getSigAlgName(); }

	public long getNotBefore()
	{
		try { return (cert == null) ? 0L : cert.getNotBefore().getTime(); }
		catch (Exception e) { return 0L; }
	}

	public long getNotAfter()
	{
		try { return (cert == null) ? 0L : cert.getNotAfter().getTime(); }
		catch (Exception e) { return 0L; }
	}

	public String getSerialNumber()
	{
		try { return (cert == null) ? null : cert.getSerialNumber().toString(16); }
		catch (Exception e) { return null; }
	}
}
