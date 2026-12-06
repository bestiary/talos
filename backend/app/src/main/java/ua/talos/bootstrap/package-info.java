@org.springframework.modulith.ApplicationModule(
        displayName = "Application Bootstrap",
        allowedDependencies = {"shared", "shared :: api", "iam :: api"}
)
package ua.talos.bootstrap;
