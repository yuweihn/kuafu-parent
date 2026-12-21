package com.yuweix.kuafu.core;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;


public abstract class SysTool {
    private static final Logger log = LoggerFactory.getLogger(SysTool.class);


    private static final String OS_NAME = "os.name";
    private static final String USER_NAME = "user.name";

    public static final String SYSTEM_WINDOWS = "Windows";
    public static final String SYSTEM_MAC_OS = "Mac OS";
    public static final String SYSTEM_LINUX = "Linux";


	public static String getSystem() {
		String osName = get(OS_NAME, "").toLowerCase(Locale.ROOT);
		if (osName.contains("windows")) {
			return SYSTEM_WINDOWS;
		} else if (osName.contains("mac os")) {
			return SYSTEM_MAC_OS;
		} else {
			return SYSTEM_LINUX;
		}
	}
	public static String get(String key) {
		return get(key, null);
	}
	public static String get(String name, String defaultValue) {
		return nullToDefault(get(name, false), defaultValue);
	}
	public static String nullToDefault(CharSequence str, String defaultStr) {
		return (str == null) ? defaultStr : str.toString();
	}
	public static String get(String name, boolean quiet) {
		String value = null;
		try {
			value = System.getProperty(name);
		} catch (SecurityException ex) {
			if (!quiet) {
				log.error("Caught a SecurityException reading the system property '{}'; " +
						"the SysTool property value will default to null. Error: {}", name, ex.getMessage(), ex);
			}
		}

		if (null == value) {
			try {
				value = System.getenv(name);
			} catch (SecurityException ex) {
				if (!quiet) {
					log.error("Caught a SecurityException reading the system env '{}'; " +
							"the SysTool env value will default to null. Error: {}", name, ex.getMessage(), ex);
				}
			}
		}
		return value;
	}

	public static Boolean isWindows() {
		return SYSTEM_WINDOWS.equals(getSystem());
	}

	public static Boolean isMacOS() {
		return SYSTEM_MAC_OS.equals(getSystem());
	}

	public static Boolean isLinux() {
		return SYSTEM_LINUX.equals(getSystem());
	}

	public static boolean hasRoot() {
		if (isLinux()) {
			String user = System.getProperty(USER_NAME);
			return "root".equalsIgnoreCase(user);
		}
		return true;
	}
}
