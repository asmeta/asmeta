asm teste

import StandardLibrary

signature:
	controlled c1: Complex
	controlled c2: Complex
	controlled r: Real
	controlled n: Natural
	controlled i: Integer
	controlled s: String
	controlled ch: Char

definitions:

	main rule r_main =
		par
			c1 := 2+i4
			c2 := i3.5
			r := 3.14
			n := 7n
			i := 42
			s := "texto com \"aspas\""
			ch := 'a'
		endpar