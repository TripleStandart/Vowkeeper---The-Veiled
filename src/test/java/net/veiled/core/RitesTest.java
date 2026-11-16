package net.veiled.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the rite checks under Gradle (gradlew test). */
public class RitesTest {
	@Test
	public void allChecks() {
		var out = RitesChecks.run();
		out.forEach(System.out::println);
		assertTrue(RitesChecks.FAILED.isEmpty(), String.join("\n", out));
	}
}
