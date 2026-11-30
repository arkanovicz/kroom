package com.republicate.kroom.webapp.velocity

import org.apache.velocity.runtime.resource.loader.ClasspathResourceLoader
import org.apache.velocity.util.ExtProperties
import java.io.Reader

/** The classpath under a path: velocity 2.4's own loader reads its root alone. */
internal class TemplatePathLoader : ClasspathResourceLoader() {
    private var path = ""

    override fun init(configuration: ExtProperties) {
        super.init(configuration)
        path = configuration.getString("path", "").trim('/')
    }

    override fun getResourceReader(name: String, encoding: String?): Reader =
        super.getResourceReader(if (path.isEmpty()) name else "$path/${name.trimStart('/')}", encoding)
}
