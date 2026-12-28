package app.tealspoon.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.tealspoon.data.FoodGroup

private fun stroke(name: String, d: String, width: Float = 2f): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(d),
        stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()

private fun filled(name: String, d: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black)).build()

private fun ring(cx: Double, cy: Double, r: Double) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

object I {
    val Today = stroke("today", "M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 10h16M8 3v4M16 3v4")
    val Box = stroke("box", "M4 8h16v12H4zM4 8l2-4h12l2 4M10 12h4")
    val Pot = stroke("pot", "M4 11h16v5a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4zM2 11h20M9 7V4M13 7V4")
    val Person = stroke("person", ring(12.0, 8.0, 4.0) + "M4 21c0-4 3.6-7 8-7s8 3 8 7")
    val Code = filled("code", "M4 5h2v14H4zM7.5 5h1v14h-1zM10 5h3v14h-3zM14.5 5h1v14h-1zM17 5h3v14h-3z")
    val Back = stroke("back", "M15 5l-7 7 7 7")
    val Next = stroke("next", "M9 5l7 7-7 7")
    val Close = stroke("close", "M6 6l12 12M18 6L6 18")
    val Plus = stroke("plus", "M12 5v14M5 12h14")
    val Minus = stroke("minus", "M5 12h14")
    val Search = stroke("search", ring(11.0, 11.0, 6.0) + "M15.5 15.5L20 20")
    val Settings = stroke("settings", "M10.05 5.69L10.26 2.97L13.74 2.97L13.95 5.69L15.08 6.16L17.16 4.38L19.62 6.84L17.84 8.92L18.31 10.05L21.03 10.26L21.03 13.74L18.31 13.95L17.84 15.08L19.62 17.16L17.16 19.62L15.08 17.84L13.95 18.31L13.74 21.03L10.26 21.03L10.05 18.31L8.92 17.84L6.84 19.62L4.38 17.16L6.16 15.08L5.69 13.95L2.97 13.74L2.97 10.26L5.69 10.05L6.16 8.92L4.38 6.84L6.84 4.38L8.92 6.16z" + ring(12.0, 12.0, 2.9), 1.8f)
    val Trophy = stroke("trophy", "M8 4h8v6a4 4 0 0 1-8 0zM8 6H4.5c0 3 1.200 4.500 3.500 4.500M16 6h3.500c0 3-1.200 4.500-3.500 4.500M12 14v3M8.500 20h7M9.500 20c0-2 1-3 2.500-3s2.500 1 2.500 3")
    val Edit = stroke("edit", "M5 19l1-4L16 5l3 3L9 18zM14 7l3 3")
    val Photo = stroke("photo", "M5 7h3l1.500-2h5L16 7h3a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1z" + ring(12.0, 13.0, 3.5))
    val Trash = stroke("trash", "M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13M10.500 11v5M13.500 11v5")
    val Light = stroke("light", "M8 3h8l-1.500 6h-5zM9.500 9v11h5V9M12 12v2")
    val Check = stroke("check", "M5 12.500l4.500 4.500L19 7")
    val Tag = stroke("tag", "M4 4h8l8 8a1.400 1.400 0 0 1 0 2l-6 6a1.400 1.400 0 0 1-2 0l-8-8zM8.200 8.200v.1")
    val Out = stroke("out", "M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")
    val Share = stroke("share", ring(18.0, 5.0, 2.6) + ring(6.0, 12.0, 2.6) + ring(18.0, 19.0, 2.6) + "M8.300 10.700l7.400-4.400M8.300 13.300l7.400 4.400")
    val Clock = stroke("clock", ring(12.0, 12.0, 8.0) + "M12 7.500V12l3 2")
    val Run = stroke("run", ring(14.5, 4.5, 1.7) + "M6 9l4-2 4 2-2.500 5 3.500 2.500L14 21M11.500 14l-2 3.500H5M14 9l1.500 2.500H19")
    val Info = stroke("info", ring(12.0, 12.0, 8.5) + "M12 11v5M12 8v.1")
    val Warn = stroke("warn", "M12 4l9 16H3zM12 10v4.500M12 17.200v.1")
    val Flame = stroke("flame", "M12 3c1 3.500 5.500 5.500 5.500 10.500A5.500 5.500 0 0 1 12 20.500a5.500 5.500 0 0 1-5.500-6c0-2.500 1.500-3.500 2-5.500 1.500.500 2.500 1.500 2.700 3C12.500 9.500 12.500 6 12 3z")
    val Scale = stroke("scale", "M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM8 11a4 4 0 0 1 8 0zM12 11l1.500-2")

    // Lebensmittelgruppen des BLS
    private val Bread = stroke("bread", "M5 11a3.500 3.500 0 0 1 2-6h10a3.500 3.500 0 0 1 2 6v8H5zM9 10v3M12 10v3M15 10v3", 1.6f)
    private val Grain = stroke("grain", "M12 21V8M12 8c-2-1.500-2-3.500 0-5 2 1.500 2 3.500 0 5zM12 12.500c-3 .3-4.500-1.200-4.500-3.700 2.800 0 4.500 1.200 4.500 3.700zM12 12.500c3 .3 4.500-1.200 4.500-3.700-2.800 0-4.500 1.200-4.500 3.700zM12 17c-3 .3-4.500-1.200-4.500-3.700 2.800 0 4.500 1.200 4.500 3.700zM12 17c3 .3 4.500-1.200 4.500-3.700-2.800 0-4.500 1.200-4.500 3.700z", 1.6f)
    private val Cake = stroke("cake", "M3 13L20 6v7M3 13h17v6H3zM3 16h17", 1.6f)
    private val Egg = stroke("egg", "M12 3.500c3.500 0 6 5 6 9.500a6 6 0 0 1-12 0c0-4.500 2.500-9.500 6-9.500zM9 13a3 3 0 0 0 3 3", 1.6f)
    private val Apple = stroke("apple", "M12 8c-2-1.800-7-1.300-7 4.200C5 16.500 8 20.500 10 20.500c1 0 1.200-.5 2-.5s1 .5 2 .5c2 0 5-4 5-8.300C19 6.700 14 6.200 12 8zM12 8c0-2.500 1-4 3-4.700", 1.6f)
    private val Carrot = stroke("carrot", "M4 20c1-5 4-10.500 7.500-11.500S17 12 15.500 15 9 19 4 20zM14 10l5-5M14.500 9.500c-.8-2.500 0-4.500 1.500-5.500M15 10c2.500.8 4.500 0 5.500-1.500M8.500 13.500l2 2", 1.6f)
    private val Nut = stroke("nut", ring(8.5, 14.5, 4.5) + ring(16.0, 9.0, 4.0) + "M6.500 13a2.500 2.500 0 0 1 2-1.500M14.500 8a2 2 0 0 1 1.500-1.200", 1.6f)
    private val Mushroom = stroke("mushroom", "M4 12c0-4.500 3.500-8 8-8s8 3.500 8 8zM10 12c0 3-.8 5-.8 6.500a2 2 0 0 0 2 2h1.600a2 2 0 0 0 2-2C14.800 17 14 15 14 12M9 8v.1M14.500 7.500v.1", 1.6f)
    private val Milk = stroke("milk", "M9 3h6M9.500 3v3.500L7 10v10.500h10V10l-2.500-3.500V3M7 13.500h10", 1.6f)
    private val Cup = stroke("cup", "M5 8h12v7a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4zM17 10h1.500a2.500 2.500 0 0 1 0 5H17M9 3v2M13 3v2", 1.6f)
    private val Wine = stroke("wine", "M7 3h10l-.5 5a4.500 4.500 0 0 1-9 0zM12 12.500V20M8.500 20.500h7M7.200 7h9.600", 1.6f)
    private val Oil = stroke("oil", "M10 3h4v4l2.500 3v10.500h-9V10L10 7zM7.500 13h9M7.500 17h9", 1.6f)
    private val Shaker = stroke("shaker", "M8 9h8l1.500 11.500h-11zM8 9V6.500a4 4 0 0 1 8 0V9M10.500 6v.1M13.500 6v.1", 1.6f)
    private val Candy = stroke("candy", ring(12.0, 12.0, 4.0) + "M8.500 10L4 7.500V13zM15.500 14l4.500 2.500V11zM10.500 13.500l3-3", 1.6f)
    private val Fish = stroke("fish", "M3 12c2.500-4 6-5.500 9-5.500s5.500 2 6.500 5.500c-1 3.500-3.500 5.500-6.500 5.500S5.500 16 3 12zM17.800 12L21.500 8v8zM7.500 11v.1M11.500 9.500c1 1.500 1 3.500 0 5", 1.6f)
    private val Meat = stroke("meat", "M5 14c-2.500-4 1-9.500 7-9.500 5 0 8.500 3 8 6.500s-3.500 3.500-5.500 5C12 18 8 19 5 14z" + ring(12.5, 9.5, 2.0), 1.6f)
    private val Drumstick = stroke("drumstick", "M10 14c-2-2.500-1.500-7 1.500-9s7-.8 8 2-1 6.500-4 8c-2 1-4 .5-5.500-1zM10 14l-3.500 3.500M6.500 17.500a1.800 1.800 0 1 0-2.200 1.500 1.800 1.800 0 1 0 2.700 1.500c.4-.6.200-1.200-.500-3z", 1.6f)
    private val Sausage = stroke("sausage", "M5 7.500c-1.500 1-1.500 3-.3 4.200C8 15 11 17.500 15.500 19.300c1.800.7 3.500-.5 3.700-2.300.1-1.400-.7-2.300-1.900-2.900-3-1.400-5.300-3.200-7.800-6C8.300 6.700 6.300 6.500 5 7.500zM3 6l2 1.500M21.500 20.500L19 18.500", 1.6f)
    private val Plate = stroke("plate", ring(12.0, 12.0, 8.5) + ring(12.0, 12.0, 4.5), 1.6f)

    fun group(g: FoodGroup): ImageVector = when (g) {
        FoodGroup.BREAD -> Bread
        FoodGroup.GRAIN -> Grain
        FoodGroup.CAKE -> Cake
        FoodGroup.EGG_PASTA -> Egg
        FoodGroup.FRUIT -> Apple
        FoodGroup.VEGETABLE -> Carrot
        FoodGroup.LEGUME -> Nut
        FoodGroup.POTATO -> Mushroom
        FoodGroup.DAIRY -> Milk
        FoodGroup.DRINK -> Cup
        FoodGroup.ALCOHOL -> Wine
        FoodGroup.FAT -> Oil
        FoodGroup.SPICE -> Shaker
        FoodGroup.SWEET -> Candy
        FoodGroup.FISH -> Fish
        FoodGroup.MEAT -> Meat
        FoodGroup.POULTRY -> Drumstick
        FoodGroup.SAUSAGE -> Sausage
        FoodGroup.DISH_VEG -> Pot
        FoodGroup.DISH_MEAT -> Plate
    }
}
