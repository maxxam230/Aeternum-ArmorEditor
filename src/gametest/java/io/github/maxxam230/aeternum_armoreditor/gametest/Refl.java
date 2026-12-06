package io.github.maxxam230.aeternum_armoreditor.gametest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Reflection into the (package-private) Modern editor internals, so the test can find its nodes. */
final class Refl {
	static Object get(Object o, String name) {
		for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
			try {
				Field f = k.getDeclaredField(name);
				f.setAccessible(true);
				return f.get(o);
			} catch (NoSuchFieldException e) {
				// try the superclass
			} catch (IllegalAccessException e) {
				throw new RuntimeException(e);
			}
		}
		throw new RuntimeException("no field " + name + " on " + o.getClass());
	}

	static int i(Object o, String name) {
		return ((Number) get(o, name)).intValue();
	}

	static Object call(Object o, String name) {
		for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
			try {
				Method m = k.getDeclaredMethod(name);
				m.setAccessible(true);
				return m.invoke(o);
			} catch (NoSuchMethodException e) {
				// next
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		}
		throw new RuntimeException("no method " + name);
	}

	private Refl() {
	}
}
