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

import java.io.IOException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;

import org.recompile.mobile.Mobile;

public class SecureConnectionImpl extends SocketConnectionImpl implements SecureConnection
{
	public SecureConnectionImpl(String name, boolean timeouts) throws IOException
	{
		super(name, timeouts);
	}

	public SecurityInfo getSecurityInfo()
	{
		SSLSession session = null;
		if (socket instanceof SSLSocket)
		{
			try
			{
				SSLSocket sslSocket = (SSLSocket) socket;
				if (sslSocket.getSession().getCipherSuite() == null
					|| "SSL_NULL_WITH_NULL_NULL".equals(sslSocket.getSession().getCipherSuite()))
				{
					sslSocket.startHandshake();
				}
				session = sslSocket.getSession();
			}
			catch (Exception e)
			{
				Mobile.log(Mobile.LOG_WARNING, SecureConnectionImpl.class.getName()
					+ ": getSecurityInfo() session unavailable: " + e.getMessage());
			}
		}
		return new SecurityInfoImpl(session);
	}
}
