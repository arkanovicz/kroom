# kroom-webapp-images

Images at the size you ask for, from your files or from elsewhere, resized by [imgproxy](https://imgproxy.net) and kept on
disk.

```kotlin
val images = Images(imgproxy = "http://imgproxy:8080", cache = File("data/cache"), local = File("data/pictures"), path = "/pictures")

fun Application.module() {
    routing { images(images) }
}
```

```kotlin
fun addresses() = listOf(
    images.url("users/ann.png", 64),                      // /pictures/users/ann.png?size=64
    images.url("https://example.com/ann.png", 64)         // signed: the route serves no address but yours
)
```

Up to 300, a size is a cropped square. Up to 900, the image fits in it. Beyond, or at 0, it is the original. When imgproxy
does not answer, the original is served.

imgproxy needs `IMGPROXY_LOCAL_FILESYSTEM_ROOT` set to your pictures as it sees them, and no public access.
