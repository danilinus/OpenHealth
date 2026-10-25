package com.example.openhealth.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Свои значки видов записей, которых нет в Material Icons. Рисуются в сетке 24×24, красятся через tint. */
object RecordIcons {
	/** Напольные весы: платформа со скруглёнными углами, в ней окошко шкалы со стрелкой. */
	val floorScale: ImageVector by lazy {
		ImageVector.Builder(name = "FloorScale", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
			.addPath(
				pathData = PathParser().parsePathString(
					// платформа и вырезанное в ней полукруглое окошко шкалы
					"M7,3 H17 A4,4 0 0 1 21,7 V17 A4,4 0 0 1 17,21 H7 A4,4 0 0 1 3,17 V7 A4,4 0 0 1 7,3 Z " +
						"M7.5,10.5 A4.5,4.5 0 0 1 16.5,10.5 Z",
				).toNodes(),
				pathFillType = PathFillType.EvenOdd,
				fill = SolidColor(Color.Black),
			)
			.addPath(
				// стрелка шкалы
				pathData = PathParser().parsePathString("M11.3,10.5 L13.9,7 L14.7,7.6 L12.7,10.5 Z").toNodes(),
				fill = SolidColor(Color.Black),
			)
			.build()
	}
}
