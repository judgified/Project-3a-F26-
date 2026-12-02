package edu.luc.cs.laufer.cs371.minijs

import scala.collection.mutable
import scala.util.Try
import Expr.*
import Statement.*

/** Semantic values arising during interpretation. */
enum Value derives CanEqual:
  case Num(value: Int)
  /** A structure instance; like the top-level memory, its fields are a mutable map, so it is shared by reference. */
  case Ins(fields: mutable.Map[String, Value])

object evaluator:

  import Value.*

  /** Mutable memory mapping variable names to their current values. */
  type Store = mutable.Map[String, Value]

  /** Keeps names in the order they were first assigned, as JavaScript does for object properties. */
  def newStore(): Store = mutable.LinkedHashMap.empty

  /** The value of assignments, loops, and empty blocks, which have no meaningful result. */
  val Void: Value = Num(0)

  private def number(e: Expr)(using Store): Int = evaluate(e) match
    case Num(n) => n
    case Ins(_) => throw IllegalArgumentException("a structure cannot be used as a number")

  /** As in JavaScript, zero is false, every other number is true, and every structure is true. */
  private def isTrue(e: Expr)(using Store): Boolean = evaluate(e) match
    case Num(n) => n != 0
    case Ins(_) => true

  /** The fields of the structure that `record` evaluates to, for accessing `field`. */
  private def fieldsOf(record: Expr, field: String)(using Store): Store = evaluate(record) match
    case Ins(fields) => fields
    case Num(_)      => throw IllegalArgumentException(s"cannot access field $field of a number")

  def evaluate(e: Expr)(using store: Store): Value = e match
    case Constant(c)  => Num(c)
    case Variable(n)  => store.getOrElse(n, throw NoSuchFieldException(n))
    case UMinus(r)    => Num(-number(r))
    case Plus(l, r)   => Num(number(l) + number(r))
    case Minus(l, r)  => Num(number(l) - number(r))
    case Times(l, r)  => Num(number(l) * number(r))
    case Div(l, r)    => Num(number(l) / number(r))
    case Mod(l, r)    => Num(number(l) % number(r))
    case Struct(fs)   =>
      val fields = newStore()
      fs.foreach((name, value) => fields(name) = evaluate(value))
      Ins(fields)
    case Select(r, f) => fieldsOf(r, f).getOrElse(f, throw NoSuchFieldException(f))

  def evaluate(s: Statement)(using store: Store): Value = s match
    case ExprStatement(e)    => evaluate(e)
    case Assign(Variable(n), r) =>
      store(n) = evaluate(r)
      Void
    case Assign(Select(record, f), r) =>
      val fields = fieldsOf(record, f)
      fields(f) = evaluate(r)
      Void
    case Cond(g, t, e)       => if isTrue(g) then evaluate(t) else e.fold(Void)(b => evaluate(b))
    case Loop(g, b)          =>
      while isTrue(g) do evaluate(b): Unit
      Void
    case Block(ss)           => evaluate(ss)

  /** A sequence of statements evaluates to the value of its last statement, or `Void` if empty. */
  def evaluate(program: List[Statement])(using Store): Value =
    program.foldLeft(Void)((_, s) => evaluate(s))

  /** Top-level entry point: any runtime failure becomes a `Failure` instead of escaping. */
  def interpret(program: List[Statement])(using Store): Try[Value] = Try(evaluate(program))

end evaluator
