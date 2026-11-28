package com.wugui.datax.executor;

import com.wugui.datatx.core.biz.model.ReturnT;
import com.wugui.datatx.core.biz.model.TriggerParam;
import com.wugui.datatx.core.handler.IJobHandler;
import com.wugui.datax.executor.service.command.BuildCommand;
import com.wugui.datax.executor.service.jobhandler.ExecutorJobHandler;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class ExecutorJobHandlerSafetyTest {

    @TempDir
    Path tempDir;

    @Test
    public void testBuildCommandPython3AndControlCharValidation() {
        String resolved = BuildCommand.resolvePythonExecutable(null);
        Assertions.assertTrue("python3".equals(resolved) || "python".equals(resolved));
        Assertions.assertEquals("/usr/bin/python3", BuildCommand.resolvePythonExecutable("/usr/bin/python3"));

        TriggerParam badParam = new TriggerParam();
        badParam.setJvmParam("-Xmx1g\nrm -rf /");
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> BuildCommand.buildDataXExecutorCmd(badParam, "/tmp/job.conf", "datax.py", "python3"));
    }

    @Test
    public void testExecutorJobHandlerNoStderrDeadlockAndCleansTempFilesAndMap() throws Exception {
        // Script that floods >128KB to stderr BEFORE writing stdout (would deadlock if stderr isn't drained concurrently)
        Path mockDataXPy = tempDir.resolve("mock_datax.py");
        String pyScript = """
                import sys, os
                # Write 160KB to stderr to exceed typical 64KB OS pipe buffer
                sys.stderr.write(('E' * 1024 + '\\n') * 160)
                sys.stderr.flush()
                # Also verify the temporary conf file exists with owner-only permissions (0600 on POSIX)
                conf_path = sys.argv[-1]
                mode = os.stat(conf_path).st_mode & 0o777
                print(f"conf_mode={oct(mode)}")
                sys.stdout.flush()
                """;
        Files.writeString(mockDataXPy, pyScript, StandardCharsets.UTF_8);

        Path jsonDir = tempDir.resolve("json_out");
        ExecutorJobHandler handler = new ExecutorJobHandler();
        setField(handler, "jsonPath", jsonDir.toString());
        setField(handler, "dataXPyPath", mockDataXPy.toString());
        setField(handler, "pythonBin", "python3");

        TriggerParam trigger = new TriggerParam();
        trigger.setJobId(1);
        trigger.setLogId(101);
        trigger.setLogDateTime(System.currentTimeMillis());
        trigger.setJobJson("{\"job\":{\"content\":[]}}");

        int beforeMapSize = IJobHandler.jobTmpFiles.size();

        CompletableFuture<ReturnT<String>> future = CompletableFuture.supplyAsync(() -> handler.execute(trigger));
        ReturnT<String> result = future.get(10, TimeUnit.SECONDS);

        Assertions.assertEquals(ReturnT.SUCCESS_CODE, result.getCode());
        // Verify jobTmpFiles map did NOT leak the process entry
        Assertions.assertEquals(beforeMapSize, IJobHandler.jobTmpFiles.size());
        // Verify temporary JSON file was deleted after execution
        try (var stream = Files.list(jsonDir)) {
            Assertions.assertEquals(0, stream.count(), "Temporary JSON conf file should be deleted after job finishes");
        }
    }

    @Test
    public void testTempJsonFileOwnerOnlyPosixPermissions() throws Exception {
        Path jsonDir = tempDir.resolve("perm_check");
        ExecutorJobHandler handler = new ExecutorJobHandler();
        setField(handler, "jsonPath", jsonDir.toString());

        var method = ExecutorJobHandler.class.getDeclaredMethod("generateTemJsonFile", String.class);
        method.setAccessible(true);
        String createdPath = (String) method.invoke(handler, "{\"secret\":\"pwd\"}");
        Path file = Path.of(createdPath);
        try {
            Assertions.assertTrue(Files.exists(file));
            Set<PosixFilePermission> perms = Files.getPosixFilePermissions(file);
            Assertions.assertFalse(perms.contains(PosixFilePermission.GROUP_READ));
            Assertions.assertFalse(perms.contains(PosixFilePermission.OTHERS_READ));
            Assertions.assertTrue(perms.contains(PosixFilePermission.OWNER_READ));
            Assertions.assertTrue(perms.contains(PosixFilePermission.OWNER_WRITE));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}
