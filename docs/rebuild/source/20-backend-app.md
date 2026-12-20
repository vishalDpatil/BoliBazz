# Backend source: package com.bolibazz

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/BoliBazzApplication.java` | 12 |

<!-- FILE: app/src/main/java/com/bolibazz/BoliBazzApplication.java -->
### `app/src/main/java/com/bolibazz/BoliBazzApplication.java`
```java
package com.bolibazz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BoliBazzApplication {

    public static void main(String[] args) {
        SpringApplication.run(BoliBazzApplication.class, args);
    }
}
```
