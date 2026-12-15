asm chooseRuleTrueIfNone

import ../../../../../../asm_examples/STDL/StandardLibrary

signature:
	domain ConcrDom subsetof Integer
	dynamic controlled foo: ConcrDom -> ConcrDom
	
definitions:
	domain ConcrDom = {1 : 5}

	main rule r_Main = 
		choose $a in ConcrDom do   foo($a) := $a
		ifnone skip

default init s0:
	function foo($x in ConcrDom) = 5
