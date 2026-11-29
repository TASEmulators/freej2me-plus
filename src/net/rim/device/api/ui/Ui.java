/*
This file is part of FreeJ2ME.

FreeJ2ME is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

FreeJ2ME is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILTY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with FreeJ2ME.  If not, see http://www.gnu.org/licenses/
*/

package net.rim.device.api.ui;

public class Ui {
	
	public static final int INCREASE_DOWN = 1;
	public static final int INCREASE_UP = -1;
	public static final int MODE_ADVANCED = 2;
	public static final int MODE_BEGINNER = 0;
	public static final int MODE_NORMAL = 1;
	public static final int UNITS_cm = 4194308;
	public static final int UNITS_cpt = 4194306;
	public static final int UNITS_m = 4;
	public static final int UNITS_mm = 2097156;
	public static final int UNITS_pm = 262148;
	public static final int UNITS_pt = 2;
	public static final int UNITS_px = 0;
	
	private static UiEngineInstance UIinstance = new UiEngineInstance(){};

	public Ui() {}

	public static int convertSize(int size,int inUnits,int outUnits) {return size;}
    public static int getIncreaseDirection() {return 0;}
	public static int getMode() {return MODE_NORMAL;}
	public static UiEngineInstance getUiEngineInstance(){return UIinstance;}
	public static UiEngine getUiEngine() {return null;}

}
