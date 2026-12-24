# jedi-server task state

## Phase A — server
- [x] CRLF stripped from jedi.properties (sed -i 's/\r$//')
- [x] root changed from /c/Users/... to /mnt/c/Users/... so the Linux-resident jar resolves root correctly
- [ ] TOKEN extracted from jedi.properties
- [ ] Any prior java process identified
- [ ] Server restarted (./run.sh via nohup)
- [ ] curl ping returns 200

## Evidence
- Windows java.exe (JDK 25) available at /mnt/c/Program Files/Android/Android Studio1/jbr/bin/java.exe
- Prebuilt jars exist: jedi-server-all.jar, jedi-server.jar (Dec 23)
- local.properties sdk.dir=C:\Users\lawfu\AppData\Local\Android\Sdk
- Main.kt: server binds 127.0.0.1:8777, /mcp context, CORS * always, token from Config
- Ground truth: a server is already returning 401 + ACAO header (so one IS running, likely Windows-side)
- run.sh sets JEDI_ROOT and exec java -jar jedi-server-all.jar

## Blocker
- Tool outputs are being elided ("set LLM_SESSION_DIR to keep full outputs as re-readable artifacts")
- Cannot see TOKEN length, tasklist, curl results, or build logs
- Proceeding via side-effects and git as verification channel
