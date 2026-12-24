package co.omise.models;

import co.omise.OmiseTest;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class ModelTypeResolverTest extends OmiseTest {
    private static final String CHARGE_FIXTURE = "/testdata/fixtures/api.omise.co/charges/chrg_test_4yq7duw15p9hdrjp8oq-get.json";
    private static final int THREADS = 8;
    private static final int ROUNDS = 5;

    @Test
    public void testKnownTypesCannotBeModified() {
        Map<String, Class> types = ModelTypeResolver.getKnownTypes();

        assertEquals(Charge.class, types.get("charge"));
        try {
            types.put("charge", Refund.class);
            fail("known types must not be modifiable");
        } catch (UnsupportedOperationException expected) {
            // expected
        }
    }

    @Test
    public void testResolvesTypeIdForEveryKnownType() {
        ModelTypeResolver resolver = new ModelTypeResolver();
        for (Map.Entry<String, Class> entry : ModelTypeResolver.getKnownTypes().entrySet()) {
            assertEquals(entry.getKey(), resolver.idFromValueAndType(null, entry.getValue()));
        }
    }

    /**
     * The first deserialization in a JVM initializes the type id table. When several threads did that at
     * the same time (for example two charge requests right after an application starts), a thread could
     * see the table before it was filled and fail with "Could not resolve type id 'charge'".
     * <p>
     * Every round loads the SDK in a new class loader, so every round is a "first deserialization".
     * </p>
     */
    @Test
    public void testConcurrentFirstDeserialization() throws Exception {
        byte[] json = getResourceBytes(CHARGE_FIXTURE);
        assertNotNull(json);

        for (int round = 1; round <= ROUNDS; round++) {
            try (URLClassLoader loader = newIsolatedClassLoader()) {
                List<Throwable> failures = deserializeConcurrently(loader, json);
                if (!failures.isEmpty()) {
                    fail("round " + round + ": " + failures.size() + " of " + THREADS
                            + " threads failed to deserialize a charge, first error: " + failures.get(0));
                }
            }
        }
    }

    private List<Throwable> deserializeConcurrently(ClassLoader loader, final byte[] json) throws Exception {
        Class<?> serializerClass = Class.forName("co.omise.Serializer", true, loader);
        final Class<?> chargeClass = Class.forName("co.omise.models.Charge", false, loader);
        final Object serializer = serializerClass.getMethod("defaultSerializer").invoke(null);
        final Method deserialize = serializerClass.getMethod("deserialize", InputStream.class, Class.class);

        final CountDownLatch ready = new CountDownLatch(THREADS);
        final CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        try {
            List<Future<Object>> results = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                results.add(executor.submit(new Callable<Object>() {
                    @Override
                    public Object call() throws Exception {
                        ready.countDown();
                        start.await();
                        return deserialize.invoke(serializer, new ByteArrayInputStream(json), chargeClass);
                    }
                }));
            }

            assertTrue("worker threads did not start", ready.await(30, TimeUnit.SECONDS));
            start.countDown();

            List<Throwable> failures = new ArrayList<>();
            for (Future<Object> result : results) {
                try {
                    Object charge = result.get(30, TimeUnit.SECONDS);
                    assertSame(chargeClass, charge.getClass());
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    failures.add(cause instanceof InvocationTargetException ? cause.getCause() : cause);
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }

    // Loads the SDK and Jackson again, with fresh static state, without going through the test class loader.
    private static URLClassLoader newIsolatedClassLoader() throws Exception {
        String[] entries = System.getProperty("java.class.path").split(File.pathSeparator);
        URL[] urls = new URL[entries.length];
        for (int i = 0; i < entries.length; i++) {
            urls[i] = new File(entries[i]).toURI().toURL();
        }
        return new URLClassLoader(urls, ClassLoader.getSystemClassLoader().getParent());
    }
}
