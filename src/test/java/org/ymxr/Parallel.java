package org.ymxr;

import java.util.concurrent.Semaphore;
import org.junit.platform.engine.ConfigurationParameters;
import org.junit.platform.engine.support.hierarchical.ParallelExecutionConfiguration;
import org.junit.platform.engine.support.hierarchical.ParallelExecutionConfigurationStrategy;

/**
 * How many tests run at the same time: {@code N} of {@code -Drig.parallel=N},
 * or the number of processors according to the JVM. JUnit reads it through
 * junit-platform.properties. Only a class with {@code @Execution(CONCURRENT)}
 * runs its tests at the same time. Such a test starts other programs, and most
 * of its time it waits for them.
 *
 * <p>JUnit adds threads while a factory waits for its tests, and can then run
 * more than N. The tests of these classes therefore also need a permit of
 * {@link #PROGRAMS} for each program, so that at most N programs run at the
 * same time.
 */
public final class Parallel implements ParallelExecutionConfigurationStrategy {

    /** The property for the number of tests at the same time. */
    static final String PARALLEL = "rig.parallel";

    /** A permit for each program that can run at the same time. */
    static final Semaphore PROGRAMS = new Semaphore(count(), true);

    private static int count() {
        String named = System.getProperty(PARALLEL, "");
        int count = named.isEmpty() ? Runtime.getRuntime().availableProcessors()
                : Integer.parseInt(named);
        if (count < 1) {
            throw new IllegalArgumentException(PARALLEL + " reads a count of 1 or more, and not "
                    + named);
        }
        return count;
    }

    @Override
    public ParallelExecutionConfiguration createConfiguration(ConfigurationParameters named) {
        int count = count();
        return new ParallelExecutionConfiguration() {
            @Override
            public int getParallelism() {
                return count;
            }

            @Override
            public int getMinimumRunnable() {
                return count;
            }

            @Override
            public int getMaxPoolSize() {
                return count + 256;
            }

            @Override
            public int getCorePoolSize() {
                return count;
            }

            @Override
            public int getKeepAliveSeconds() {
                return 30;
            }
        };
    }
}
