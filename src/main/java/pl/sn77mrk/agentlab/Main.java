package pl.sn77mrk.agentlab;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;

/** {@code eval} (default) runs the golden questions and writes results/REPORT.md; {@code ask "<question>"} asks once. */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        var handbook = Handbook.bundled(new HashingEmbeddingModel());
        if (args.length >= 2 && args[0].equals("ask")) {
            TraceSink sink = events -> { };
            String host = System.getenv("LANGFUSE_HOST");
            if (host != null) {
                sink = new LangfuseHttpSink(host, System.getenv("LANGFUSE_PUBLIC_KEY"), System.getenv("LANGFUSE_SECRET_KEY"));
            }
            System.out.println(new AgentApp(ScriptedModel.Mode.NORMAL, true, sink, Clock.systemUTC(), handbook).ask(args[1]));
            return;
        }
        var report = Eval.report(Eval.run(handbook));
        System.out.println(report);
        Files.createDirectories(Path.of("results"));
        Files.writeString(Path.of("results/REPORT.md"), report);
    }
}
