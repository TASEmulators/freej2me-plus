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
package javax.bluetooth;

import java.util.Enumeration;
import java.util.Vector;

public class DataElement
{
	public static final int NULL     = 0x00;
	public static final int U_INT_1  = 0x08;
	public static final int U_INT_2  = 0x09;
	public static final int U_INT_4  = 0x0A;
	public static final int U_INT_8  = 0x0B;
	public static final int U_INT_16 = 0x0C;
	public static final int INT_1    = 0x10;
	public static final int INT_2    = 0x11;
	public static final int INT_4    = 0x12;
	public static final int INT_8    = 0x13;
	public static final int INT_16   = 0x14;
	public static final int UUID     = 0x18;
	public static final int STRING   = 0x20;
	public static final int BOOL     = 0x28;
	public static final int DATSEQ   = 0x30;
	public static final int DATALT   = 0x38;
	public static final int URL      = 0x40;

	private final int dataType;
	private boolean boolValue;
	private long longValue;
	private Object objValue;
	private Vector elements;

	public DataElement(boolean bool)
	{
		this.dataType = BOOL;
		this.boolValue = bool;
	}

	public DataElement(int valueType)
	{
		if (valueType != NULL && valueType != DATSEQ && valueType != DATALT) { throw new IllegalArgumentException("Invalid type for DataElement: " + valueType); }
	   
		this.dataType = valueType;
		if (valueType == DATSEQ || valueType == DATALT) { this.elements = new Vector(); }
	}

	public DataElement(int valueType, long value)
	{
		validateIntType(valueType, value);
		this.dataType = valueType;
		this.longValue = value;
	}

	public DataElement(int valueType, Object value)
	{
		if (value == null) { throw new NullPointerException("Value cannot be null"); }
		
		if (valueType == UUID)
		{
			if (!(value instanceof UUID)) { throw new IllegalArgumentException("Expected UUID instance"); }
		}
		else if (valueType == STRING || valueType == URL)
		{
			if (!(value instanceof String)) { throw new IllegalArgumentException("Expected String instance"); }
		}
		else { throw new IllegalArgumentException("Invalid object DataElement type: " + valueType); }
		this.dataType = valueType;
		this.objValue = value;
	}

	private static void validateIntType(int type, long val)
	{
		switch (type)
		{
			case U_INT_1:
				if (val < 0L || val > 0xFFL) { throw new IllegalArgumentException("Out of U_INT_1 range"); }
				break;
			case U_INT_2:
				if (val < 0L || val > 0xFFFFL) { throw new IllegalArgumentException("Out of U_INT_2 range"); }
				break;
			case U_INT_4:
				if (val < 0L || val > 0xFFFFFFFFL) { throw new IllegalArgumentException("Out of U_INT_4 range"); }
				break;
			case U_INT_8:
				if (val < 0L) { throw new IllegalArgumentException("U_INT_8 cannot be negative"); }
				break;
			case INT_1:
				if (val < Byte.MIN_VALUE || val > Byte.MAX_VALUE) { throw new IllegalArgumentException("Out of INT_1 range"); }
				break;
			case INT_2:
				if (val < Short.MIN_VALUE || val > Short.MAX_VALUE) { throw new IllegalArgumentException("Out of INT_2 range"); }
				break;
			case INT_4:
				if (val < Integer.MIN_VALUE || val > Integer.MAX_VALUE) { throw new IllegalArgumentException("Out of INT_4 range"); }
				break;
			case INT_8:
				break;
			default:
				throw new IllegalArgumentException("Invalid integer DataElement type: " + type);
		}
	}

	public int getDataType() { return dataType; }

	public boolean getBoolean()
	{
		if (dataType != BOOL) { throw new ClassCastException("DataElement is not BOOL"); }
		return boolValue;
	}

	public long getLong()
	{
		switch (dataType)
		{
			case U_INT_1:
			case U_INT_2:
			case U_INT_4:
			case U_INT_8:
			case INT_1:
			case INT_2:
			case INT_4:
			case INT_8:
				return longValue;
			default:
				throw new ClassCastException("DataElement is not an integer type");
		}
	}

	public Object getValue()
	{
		if (dataType == DATSEQ || dataType == DATALT) { return elements.elements(); }
		
		return objValue;
	}

	public int getSize()
	{
		if (dataType != DATSEQ && dataType != DATALT) { throw new ClassCastException("DataElement is not DATSEQ or DATALT"); }
		
		return elements.size();
	}

	@SuppressWarnings("unchecked")
	public void addElement(DataElement elem)
	{
		if (dataType != DATSEQ && dataType != DATALT) { throw new ClassCastException("DataElement is not DATSEQ or DATALT"); }
		if (elem == null) { throw new NullPointerException("Element cannot be null"); }
		
		elements.addElement(elem);
	}

	@SuppressWarnings("unchecked")
	public void insertElementAt(DataElement elem, int index)
	{
		if (dataType != DATSEQ && dataType != DATALT) { throw new ClassCastException("DataElement is not DATSEQ or DATALT"); }
		if (elem == null) { throw new NullPointerException("Element cannot be null"); }
		
		elements.insertElementAt(elem, index);
	}

	public boolean removeElement(DataElement elem)
	{
		if (dataType != DATSEQ && dataType != DATALT) { throw new ClassCastException("DataElement is not DATSEQ or DATALT"); }
		if (elem == null) { throw new NullPointerException("Element cannot be null"); }
		
		return elements.removeElement(elem);
	}
}
