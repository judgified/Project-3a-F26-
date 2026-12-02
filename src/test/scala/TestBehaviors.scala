package edu.luc.cs.laufer.cs371.minijs

import scala.collection.immutable.ListMap
import org.json4s.JsonAST.{JInt, JValue}
import org.json4s.native.JsonMethods.parse as parseJson
import org.scalatest.funsuite.AnyFunSuite
import TestFixtures.*
import Expr.*
import Statement.*
import behaviors.*

class TestToJson extends AnyFunSuite:

  given CanEqual[JValue, JValue] = CanEqual.derived

  test("constants become JSON numbers") {
    assert(toJson(Constant(42)) == JInt(42))
  }

  test("variables and unary minus become single-key objects") {
    assert(toJson(Variable("x")) == parseJson("""{ "Variable": "x" }"""))
    assert(toJson(UMinus(Constant(3))) == parseJson("""{ "UMinus": 3 }"""))
  }

  test("binary operators hold their operands in an array") {
    assert(toJson(complex1) == parseJson("""
      { "Div": [
        { "Minus": [
          { "Plus": [1, 2] },
          { "Times": [3, 4] }
        ] },
        5
      ] }
    """))
  }

  test("expression statements and assignments") {
    assert(toJson(ExprStatement(Variable("x"))) == parseJson("""{ "ExprStatement": { "Variable": "x" } }"""))
    assert(toJson(simpleAssign._2) == parseJson("""
      [ { "Assign": { "left": { "Variable": "x" }, "right": 5 } } ]
    """))
  }

  test("conditional without else omits the else field") {
    assert(toJson(ifWithoutElse._2) == parseJson("""
      [ { "Cond": {
        "guard": 1,
        "then": { "Block": [ { "Assign": { "left": { "Variable": "x" }, "right": 2 } } ] }
      } } ]
    """))
  }

  test("conditional with else") {
    assert(toJson(ifWithElse._2) == parseJson("""
      [ { "Cond": {
        "guard": 1,
        "then": { "Block": [ { "Assign": { "left": { "Variable": "x" }, "right": 2 } } ] },
        "else": { "Block": [ { "Assign": { "left": { "Variable": "x" }, "right": 3 } } ] }
      } } ]
    """))
  }

  test("nested loop inside conditional") {
    assert(toJson(nested._2) == parseJson("""
      [ { "Cond": {
        "guard": { "Plus": [ { "Plus": [ { "UMinus": 3 }, 4 ] }, { "Times": [5, 6] } ] },
        "then": { "Block": [
          { "Loop": {
            "guard": 0,
            "body": { "Block": [
              { "Assign": { "left": { "Variable": "x" }, "right": 3 } },
              { "Assign": { "left": { "Variable": "y" }, "right": 5 } },
              { "Block": [ { "Assign": { "left": { "Variable": "xy" }, "right": 88 } } ] }
            ] }
          } }
        ] }
      } } ]
    """))
  }

  test("structures become JSON objects of their fields") {
    assert(toJson(structCreation._2) == parseJson("""
      [ { "Assign": {
        "left": { "Variable": "x" },
        "right": { "Struct": { "a": { "Plus": [3, 4] }, "b": { "Plus": [5, 6] } } }
      } } ]
    """))
    assert(toJson(Struct(ListMap.empty)) == parseJson("""{ "Struct": {} }"""))
  }

  test("field selections nest their record and name the field") {
    assert(toJson(assignChainedField._2) == parseJson("""
      [ { "Assign": {
        "left": { "Select": {
          "record": { "Select": {
            "record": { "Select": { "record": { "Variable": "list" }, "field": "tail" } },
            "field": "tail"
          } },
          "field": "head"
        } },
        "right": 4
      } } ]
    """))
  }

  test("empty program and empty block") {
    assert(toJson(List.empty[Statement]) == parseJson("[]"))
    assert(toJson(Block(Nil)) == parseJson("""{ "Block": [] }"""))
  }

end TestToJson

class TestUnparser extends AnyFunSuite:

  test("expressions are infix with only the parentheses that are needed") {
    assert(unparse(complex1) == "(1 + 2 - 3 * 4) / 5")
    assert(unparse(complex2) == "(1 + 2 - -3 * 4) % 5")
    assert(unparse(complex3) == "(1 + y2 - 3 * y4) / 5")
  }

  test("right-nested operators of equal precedence keep their parentheses") {
    assert(unparse(Minus(Constant(1), Minus(Constant(2), Constant(3)))) == "1 - (2 - 3)")
    assert(unparse(Div(Constant(8), Times(Constant(4), Constant(2)))) == "8 / (4 * 2)")
    assert(unparse(Minus(Minus(Constant(1), Constant(2)), Constant(3))) == "1 - 2 - 3")
  }

  test("unary minus parenthesizes compound operands only") {
    assert(unparse(UMinus(Variable("x"))) == "-x")
    assert(unparse(UMinus(UMinus(Variable("x")))) == "--x")
    assert(unparse(UMinus(Plus(Variable("x"), Constant(1)))) == "-(x + 1)")
    assert(unparse(Times(UMinus(Constant(3)), Constant(4))) == "-3 * 4")
  }

  test("each top-level statement is on its own line") {
    assert(unparse(twoAssigns._2) == "x = 5;\ny = 7;")
    assert(unparse(exprStatement._2) == "(1 + y2 - 3 * y4) / 5;")
  }

  test("if without else") {
    assert(unparse(ifWithoutElse._2) ==
      """if (1) {
        |  x = 2;
        |}""".stripMargin)
  }

  test("if with else") {
    assert(unparse(ifWithElse._2) ==
      """if (1) {
        |  x = 2;
        |} else {
        |  x = 3;
        |}""".stripMargin)
  }

  test("while loop") {
    assert(unparse(whileLoop._2) ==
      """while (y) {
        |  r = r + x;
        |  y = y - 1;
        |}""".stripMargin)
  }

  test("nested statements are indented two spaces per level") {
    assert(unparse(nested._2) ==
      """if (-3 + 4 + 5 * 6) {
        |  while (0) {
        |    x = 3;
        |    y = 5;
        |    {
        |      xy = 88;
        |    }
        |  }
        |}""".stripMargin)
  }

  test("empty blocks and empty programs") {
    assert(unparse(List(Block(Nil))) == "{\n}")
    assert(unparse(List(Cond(Variable("x"), Block(Nil), Some(Block(Nil))))) == "if (x) {\n} else {\n}")
    assert(unparse(Nil) == "")
  }

  test("structures are written inline with their fields in source order") {
    assert(unparse(structCreation._2) == "x = { a: 3 + 4, b: 5 + 6 };")
    assert(unparse(linkedList._2) == "list = { head: 1, tail: { head: 2, tail: { head: 3, tail: 0 } } };")
    assert(unparse(emptyStruct._2) == "r = {};")
  }

  test("field selections and field assignments use dot notation") {
    assert(unparse(chainedSelection._2) == "list.tail.tail.head;")
    assert(unparse(assignChainedField._2) == "list.tail.tail.head = 4;")
    assert(unparse(negatedSelection._2) == "y = -x.a * 2;")
    assert(unparse(courseTotal._2) ==
      "r.course1.totalScore = r.course1.firstExamScore + r.course1.secondExamScore;")
  }

  test("an expression statement starting with a structure is parenthesized so it is not read as a block") {
    assert(unparse(structStatement._2) == "({ a: 1 });")
    assert(unparse(List(ExprStatement(Struct(ListMap.empty)))) == "({});")
    assert(unparse(List(ExprStatement(Plus(Struct(ListMap.empty), Constant(1))))) == "({} + 1);")
    assert(MiniJSParser.parse("({} + 1);").get == List(ExprStatement(Plus(Struct(ListMap.empty), Constant(1)))))
  }

  test("loops over structures are indented like other loops") {
    assert(unparse(listSumLoop._2) ==
      """while (curr) {
        |  sum = sum + curr.head;
        |  curr = curr.tail;
        |}""".stripMargin)
  }

  for (input, expected) <- validPrograms do
    test(s"round trip: ${input.replace("\n", "\\n")}") {
      val unparsed = unparse(expected)
      assert(MiniJSParser.parse(unparsed).get == expected, unparsed)
      assert(unparse(MiniJSParser.parse(unparsed).get) == unparsed)
    }

end TestUnparser

class TestMiniJSRepl extends AnyFunSuite:

  test("REPL output includes the echoed source, AST, pretty JSON, and unparsed source") {
    val output = MiniJSRepl.format("x = 5;")
    assert(output.contains("You entered: x = 5;"))
    assert(output.contains("The parsed statements are:\nBlock(List(Assign(Variable(x),Constant(5))))"))
    assert(output.contains("The corresponding JSON structure is:\n["))
    assert(output.contains("The unparsed statements are:\nx = 5;"))
    assert(output.endsWith("It evaluates to Success(Num(0))\nMemory: Map(x -> Num(5))"))
  }

  test("REPL output reports malformed input and unchanged memory") {
    val output = MiniJSRepl.format("x = ;")
    assert(output.startsWith("You entered: x = ;\nParse error at line 1, column"))
    assert(output.endsWith("\nMemory: Map()"))
  }

  test("multiline REPL input parses as one program and formats each statement separately") {
    val output = MiniJSRepl.format("x = 5;\ny = 7;")
    assert(output.contains("You entered: x = 5;\ny = 7;"))
    assert(output.contains("The unparsed statements are:\nx = 5;\ny = 7;\nIt evaluates to Success(Num(0))"))
    assert(output.contains("x -> Num(5)") && output.contains("y -> Num(7)"))
  }

  test("REPL reports evaluation results") {
    val output = MiniJSRepl.format("1 + 2;")
    assert(output.endsWith("It evaluates to Success(Num(3))\nMemory: Map()"))
  }

  test("REPL formats structures in results and memory in field insertion order") {
    val output = MiniJSRepl.format("x = { b: 2, a: 1 }; x;")
    assert(output.endsWith(
      "It evaluates to Success(Ins(Map(b -> Num(2), a -> Num(1))))\n" +
        "Memory: Map(x -> Ins(Map(b -> Num(2), a -> Num(1))))"))
  }

  test("REPL memory persists across inputs") {
    val store = evaluator.newStore()
    assert(MiniJSRepl.format("x = 3;", store).endsWith("It evaluates to Success(Num(0))\nMemory: Map(x -> Num(3))"))
    assert(MiniJSRepl.format("x + 1;", store).endsWith("It evaluates to Success(Num(4))\nMemory: Map(x -> Num(3))"))
  }

  test("REPL formats the nested-records example and final memory") {
    val program = """
      r = {};
      r.course1 = {};
      r.course1.firstExamScore = 25;
      r.course1.secondExamScore = 35;
      r.course1.totalScore = r.course1.firstExamScore + r.course1.secondExamScore;
      r.course2 = r.course1;
    """
    val store = evaluator.newStore()
    val output = MiniJSRepl.format(program, store)
    assert(output.endsWith(
      "It evaluates to Success(Num(0))\n" +
        "Memory: Map(r -> Ins(Map(course1 -> Ins(Map(firstExamScore -> Num(25), " +
        "secondExamScore -> Num(35), totalScore -> Num(60))), " +
        "course2 -> Ins(Map(firstExamScore -> Num(25), secondExamScore -> Num(35), " +
        "totalScore -> Num(60))))))"))
  }

  test("REPL shows linked-list memory before and after the loop and its final result") {
    val store = evaluator.newStore()
    val beforeLoop = MiniJSRepl.format(
      linkedList._1 + " sum = 0; curr = list;", store)
    val third = "Ins(Map(head -> Num(3), tail -> Num(0)))"
    val second = s"Ins(Map(head -> Num(2), tail -> $third))"
    val listValue = s"Ins(Map(head -> Num(1), tail -> $second))"
    assert(beforeLoop.endsWith(
      s"Memory: Map(curr -> $listValue, list -> $listValue, sum -> Num(0))"))

    val afterLoop = MiniJSRepl.format(listSumLoop._1, store)
    assert(afterLoop.endsWith(
      s"Memory: Map(curr -> Num(0), list -> $listValue, sum -> Num(6))"))
    assert(MiniJSRepl.format("sum;", store).endsWith(
      s"It evaluates to Success(Num(6))\nMemory: Map(curr -> Num(0), list -> $listValue, sum -> Num(6))"))
  }

  test("REPL reports missing-field failures without changing memory") {
    val store = evaluator.newStore()
    MiniJSRepl.format("record = { present: 1 };", store)
    val memoryBefore = MiniJSRepl.memory(store)
    val output = MiniJSRepl.format("record.missing;", store)
    assert(output.endsWith(
      s"It evaluates to Failure(java.lang.NoSuchFieldException: missing)\n$memoryBefore"))
    assert(MiniJSRepl.memory(store) == memoryBefore)
  }

  test("REPL renders self-referencing structures and accepts the next input") {
    val store = evaluator.newStore()
    val cycle = MiniJSRepl.format("a = {}; a.self = a; a.self;", store)
    assert(cycle.endsWith(
      "It evaluates to Success(Ins(Map(self -> Ins(<cycle>))))\n" +
        "Memory: Map(a -> Ins(Map(self -> Ins(<cycle>))))"))
    assert(MiniJSRepl.format("1 + 1;", store).endsWith(
      "It evaluates to Success(Num(2))\nMemory: Map(a -> Ins(Map(self -> Ins(<cycle>))))"))
  }

  test("REPL reports runtime failures and continues with prior memory") {
    val store = evaluator.newStore()
    val failed = MiniJSRepl.format("x = 3; missing;", store)
    assert(failed.endsWith("It evaluates to Failure(java.lang.NoSuchFieldException: missing)\nMemory: Map(x -> Num(3))"))
    assert(MiniJSRepl.format("x + 1;", store).endsWith("It evaluates to Success(Num(4))\nMemory: Map(x -> Num(3))"))
  }

  test("REPL reports parse errors and accepts the next input") {
    val store = evaluator.newStore()
    assert(MiniJSRepl.format("x = ;", store).contains("Parse error at line 1, column"))
    assert(MiniJSRepl.format("2 + 2;", store).endsWith("It evaluates to Success(Num(4))\nMemory: Map()"))
  }

  test("memory is shown for any number of variables") {
    val store = evaluator.newStore()
    assert(MiniJSRepl.memory(store) == "Memory: Map()")
    MiniJSRepl.format("a = 1; b = 2; c = 3; d = 4; e = 5; f = 6;", store)
    val shown = MiniJSRepl.memory(store)
    assert(shown.startsWith("Memory: Map(") && shown.endsWith(")"))
    assert(List("a", "b", "c", "d", "e", "f").zipWithIndex.forall((n, i) => shown.contains(s"$n -> Num(${i + 1})")))
  }

  test("REPL replays the sample sessions from the assignment") {
    assert(MiniJSRepl.format("x = 3;").endsWith(
      "It evaluates to Success(Num(0))\nMemory: Map(x -> Num(3))"))

    assert(MiniJSRepl.format("{ x = 7; x; }").endsWith(
      "It evaluates to Success(Num(7))\nMemory: Map(x -> Num(7))"))

    val store = evaluator.newStore()
    assert(MiniJSRepl.format("x = 2; y = 3; r = 0; while (y) { r = r + x ; y = y - 1; }", store).endsWith(
      "It evaluates to Success(Num(0))\nMemory: Map(r -> Num(6), x -> Num(2), y -> Num(0))"))
    assert(MiniJSRepl.format("z;", store).endsWith(
      "It evaluates to Failure(java.lang.NoSuchFieldException: z)\nMemory: Map(r -> Num(6), x -> Num(2), y -> Num(0))"))
  }

  test("memory lists variables in alphabetical order") {
    val store = evaluator.newStore()
    MiniJSRepl.format("zeta = 1; alpha = 2; mid = 3;", store)
    assert(MiniJSRepl.memory(store) == "Memory: Map(alpha -> Num(2), mid -> Num(3), zeta -> Num(1))")
  }

end TestMiniJSRepl
