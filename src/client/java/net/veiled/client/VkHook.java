package net.veiled.client;

/** Asks Vowkeeper's client to read Super Productivity now (so pledges see fresh data). Only loaded when Vowkeeper is installed. */
final class VkHook {
	private VkHook() {}

	static void sync() {
		try { net.vowkeeper.client.ClientState.syncSoon(); }
		catch (Throwable ignored) { /* an older or newer Vowkeeper: it reads SP every minute anyway */ }
	}
}
