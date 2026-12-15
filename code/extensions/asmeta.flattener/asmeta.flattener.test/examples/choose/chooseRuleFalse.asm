asm chooseRuleFalse

import ../../../../../../asm_examples/STDL/StandardLibrary

signature:
	domain ConcrDom subsetof Integer
	dynamic controlled foo: ConcrDom -> ConcrDom
	
definitions:
	domain ConcrDom = {1 : 5}

	main rule r_Main = 
		par
		    choose $a in ConcrDom with false do   foo($a) := $a
		    choose $b in ConcrDom with false do   foo($b) := $b +1 ifnone foo($b) := $b -1
		endpar

default init s0:
	function foo($x in ConcrDom) = 5
